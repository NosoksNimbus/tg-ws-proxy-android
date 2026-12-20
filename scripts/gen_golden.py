#!/usr/bin/env python3
"""Generate golden test vectors for rust-core from the ORIGINAL Python implementation.

Usage (from the repo root):

    PYTHONPATH=/path/to/tg-ws-proxy python3 scripts/gen_golden.py [--out rust-core/tests/golden]

Needs only the standard library plus whatever the original proxy needs for the
code paths used here (`cryptography` for AES-CTR, optional: the original falls
back to libcrypto). Heavy network deps of the original (httpx, h2, ...) are
stubbed when not installed, since only pure functions are exercised.

Everything is deterministic: fixed secrets/inputs, time.time() and all randomness
inside the original are patched.
"""
import argparse
import hashlib
import hmac
import importlib
import json
import os
import struct
import sys
from pathlib import Path
from unittest import mock


def import_original():
    """Import the original modules, stubbing missing third-party packages."""
    for _ in range(40):
        try:
            tg = importlib.import_module("proxy.tg_ws_proxy")
            bridge = importlib.import_module("proxy.bridge")
            ftls = importlib.import_module("proxy.fake_tls")
            return tg, bridge, ftls
        except ModuleNotFoundError as e:
            name = e.name or ""
            if not name or name.split(".")[0] == "proxy":
                raise
            parts = name.split(".")
            for i in range(1, len(parts) + 1):
                sys.modules.setdefault(".".join(parts[:i]), mock.MagicMock())
    raise RuntimeError("could not import original proxy; set PYTHONPATH to it")


tg, bridge, ftls = import_original()

H = bytes.fromhex


def det_bytes(label: str, n: int) -> bytes:
    """Deterministic pseudo-random bytes."""
    out = b""
    i = 0
    while len(out) < n:
        out += hashlib.sha256(f"{label}/{i}".encode()).digest()
        i += 1
    return out[:n]


def ctr_stream(cipher, n):
    return cipher.update(b"\x00" * n)


# ---------------------------------------------------------------- (a) obfuscation

def gen_obf():
    cases = []
    for idx, (tag, dc) in enumerate([
        (b"\xef" * 4, 2),
        (b"\xee" * 4, -4),
        (b"\xdd" * 4, 5),
        (b"\xef" * 4, -203),
        (b"\xdd" * 4, 1),
    ]):
        secret = det_bytes(f"obf-secret/{idx}", 16)
        init = bytearray(det_bytes(f"obf-init/{idx}", 64))
        init[0] = 0x41  # not 0xef; irrelevant for our parser, keeps it realistic
        # craft bytes 56..64 so that decryption with the secret yields tag+dc
        prekey_iv = bytes(init[8:56])
        key = hashlib.sha256(prekey_iv[:32] + secret).digest()
        c = tg.Cipher(tg.algorithms.AES(key), tg.modes.CTR(prekey_iv[32:])).encryptor()
        ks = ctr_stream(c, 64)
        plain_tail = tag + struct.pack("<h", dc) + b"\x12\x34"
        for i in range(8):
            init[56 + i] = plain_tail[i] ^ ks[56 + i]
        init = bytes(init)

        hs = tg._try_handshake(init, secret)
        assert hs is not None
        dc_id, is_media, proto_tag, dec_pi = hs
        assert (dc_id, is_media, proto_tag) == (abs(dc), dc < 0, tag)

        relay_init = det_bytes(f"obf-relay/{idx}", 64)
        ctx = tg._build_crypto_ctx(dec_pi, secret, relay_init)
        n = 96  # covers multiple AES blocks and a non-block-aligned tail
        cases.append({
            "secret": secret.hex(),
            "client_init": init.hex(),
            "dc": dc_id,
            "media": is_media,
            "tag": proto_tag.hex(),
            "prekey_iv": dec_pi.hex(),
            "relay_init": relay_init.hex(),
            "keystream_len": n,
            # keystream is taken AFTER the 64-byte skip where the original does it
            "clt_dec_ks": ctr_stream(ctx.clt_dec, n).hex(),
            "clt_enc_ks": ctr_stream(ctx.clt_enc, n).hex(),
            "tg_enc_ks": ctr_stream(ctx.tg_enc, n).hex(),
            "tg_dec_ks": ctr_stream(ctx.tg_dec, n).hex(),
        })

    # wrong secret / unknown protocol must be rejected
    secret = det_bytes("obf-secret/0", 16)
    bad = bytes(det_bytes("obf-bad", 64))
    rejected = []
    for s, data in [(det_bytes("other-secret", 16), H(cases[0]["client_init"])), (secret, bad)]:
        r = tg._try_handshake(data, s)
        rejected.append({"secret": s.hex(), "client_init": data.hex(), "accepted": r is not None})
    return {"cases": cases, "rejected": rejected}


# ---------------------------------------------------------------- (b) fake TLS

def build_client_hello(secret, ts, suites, key_shares, session_id):
    """A syntactically valid TLS ClientHello record with HMAC random + timestamp."""
    exts = b""
    shares = b"".join(struct.pack(">HH", g, len(k)) + k for g, k in key_shares)
    exts += struct.pack(">HH", 0x0033, 2 + len(shares)) + struct.pack(">H", len(shares)) + shares
    exts += struct.pack(">HHH", 0x002b, 3, 0x0203)[:4] + b"\x02\x03\x04"
    body = (b"\x03\x03" + b"\x00" * 32 + bytes([len(session_id)]) + session_id
            + struct.pack(">H", 2 * len(suites)) + b"".join(struct.pack(">H", s) for s in suites)
            + b"\x01\x00" + struct.pack(">H", len(exts)) + exts)
    msg = b"\x01" + struct.pack(">I", len(body))[1:] + body
    rec = b"\x16\x03\x01" + struct.pack(">H", len(msg)) + msg
    expected = hmac.new(secret, rec, hashlib.sha256).digest()
    rnd = expected[:28] + bytes(a ^ b for a, b in zip(struct.pack("<I", ts), expected[28:32]))
    out = bytearray(rec)
    out[11:43] = rnd
    return bytes(out), expected, rnd


def gen_fake_tls():
    out = {"client_hello": [], "server_hello": []}
    fixed_now = 1_700_000_000
    specs = [
        ("x25519-basic", [0x1301, 0x1302, 0xc02b], [(0x001d, det_bytes("ks-x", 32))]),
        ("suite-1303", [0xc02b, 0x1303, 0x1302], [(0x001d, det_bytes("ks-x2", 32))]),
        ("mlkem", [0x1302, 0x1301], [(0x11ec, det_bytes("ks-ml", 1216)), (0x001d, det_bytes("ks-x3", 32))]),
        ("no-tls13-suite", [0xc02b, 0xc02f], [(0x001d, det_bytes("ks-x4", 32))]),
    ]
    for i, (name, suites, shares) in enumerate(specs):
        secret = det_bytes(f"tls-secret/{i}", 16)
        sid = det_bytes(f"tls-sid/{i}", 32)
        ts = fixed_now - 5 * i
        data, expected, rnd = build_client_hello(secret, ts, suites, shares, sid)
        with mock.patch.object(ftls.time, "time", return_value=float(fixed_now)):
            res = ftls.verify_client_hello(data, secret)
        assert res is not None and res[0] == rnd and res[1] == sid and res[2] == ts
        info = ftls.parse_client_hello(data)

        # server hello with all randomness pinned
        appdata_len = 100 + 7 * i
        x_pub = det_bytes(f"srv-x25519/{i}", 32)
        x_pub = x_pub[:31] + bytes([x_pub[31] & 0x7F])
        ct = det_bytes(f"srv-ct/{i}", 1088)
        junk = det_bytes(f"srv-junk/{i}", appdata_len)

        def fake_urandom(n, _ct=ct, _junk=junk):
            return _ct if n == 1088 else _junk

        ftls.set_profiled_appdata_len(appdata_len)
        with mock.patch.object(ftls, "_x25519_public_key", return_value=x_pub), \
             mock.patch.object(ftls.os, "urandom", fake_urandom):
            sh = ftls.build_server_hello(secret, rnd, sid, info)
        ftls.set_profiled_appdata_len(None)

        # locate random regions so the Rust test can mask them
        kx = ct + x_pub if suites and shares[0][0] == 0x11ec else x_pub
        kx_off = sh.index(kx)
        app_off = len(sh) - appdata_len
        zeroed = bytearray(sh)
        zeroed[11:43] = b"\x00" * 32
        assert hmac.new(secret, rnd + bytes(zeroed), hashlib.sha256).digest() == sh[11:43]

        out["client_hello"].append({
            "name": name, "secret": secret.hex(), "timestamp": ts, "now": fixed_now,
            "client_hello": data.hex(), "hmac_expected": expected.hex(),
            "random": rnd.hex(), "session_id": sid.hex(),
        })
        out["server_hello"].append({
            "name": name, "secret": secret.hex(), "client_hello": data.hex(),
            "appdata_len": appdata_len, "server_hello": sh.hex(),
            "server_random": sh[11:43].hex(),
            "kx_off": kx_off, "kx_len": len(kx), "app_off": app_off,
            "suite": struct.unpack(">H", sh[5 + 4 + 2 + 32 + 1 + 32:][:2])[0],
        })

    # rejections: wrong secret, tampered body, stale timestamp
    secret = det_bytes("tls-secret/0", 16)
    good, _, _ = build_client_hello(secret, fixed_now, [0x1301], [(0x001d, b"k" * 32)], b"s" * 32)
    tampered = bytearray(good)
    tampered[60] ^= 1
    stale, _, _ = build_client_hello(secret, fixed_now - 10_000, [0x1301], [(0x001d, b"k" * 32)], b"s" * 32)
    rej = []
    for name, data, s in [("wrong-secret", good, det_bytes("zz", 16)),
                          ("tampered", bytes(tampered), secret),
                          ("stale", stale, secret)]:
        with mock.patch.object(ftls.time, "time", return_value=float(fixed_now)):
            r = ftls.verify_client_hello(data, s)
        rej.append({"name": name, "secret": s.hex(), "client_hello": data.hex(),
                    "now": fixed_now, "accepted": r is not None})
    out["client_hello_rejected"] = rej
    return out


# ---------------------------------------------------------------- (c) MsgSplitter

def gen_splitter():
    cases = []
    stream_rng = lambda l, n: det_bytes(l, n)

    def abridged(payload_words):
        n = len(payload_words) // 4
        if n < 0x7F:
            return bytes([n]) + payload_words
        return b"\x7f" + n.to_bytes(3, "little") + payload_words

    def intermediate(payload, flag=0):
        return (len(payload) | flag).to_bytes(4, "little") + payload

    msgs_abr = [abridged(stream_rng(f"a{i}", 4 * k)) for i, k in enumerate([1, 5, 127, 200, 3])]
    msgs_int = [intermediate(stream_rng(f"i{i}", k)) for i, k in enumerate([8, 40, 4, 300])]
    msgs_pad = [intermediate(stream_rng(f"p{i}", k)) for i, k in enumerate([16, 20, 36])]
    # quickack bit set on the length must be masked
    msgs_int.append(intermediate(stream_rng("iq", 12), flag=0x80000000))
    msgs_abr.append(bytes([0x80 | 2]) + stream_rng("aq", 8))

    def run(name, proto, stream, chunk_sizes, garbage_tail=b""):
        # the 'plain' side is the decrypted stream, the 'cipher' side is any other
        # bytes of equal length (XOR mask), as the real proxy passes encrypted data
        mask = det_bytes("mask/" + name, len(stream) + len(garbage_tail))
        plain = stream + garbage_tail
        cipher = bytes(a ^ b for a, b in zip(plain, mask))
        sp = bridge.MsgSplitter(proto)
        steps = []
        pos = 0
        for sz in chunk_sizes:
            if pos >= len(plain):
                break
            c, p = cipher[pos:pos + sz], plain[pos:pos + sz]
            pos += sz
            steps.append({"cipher": c.hex(), "plain": p.hex(),
                          "parts": [x.hex() for x in sp.split(c, p)]})
        if pos < len(plain):
            c, p = cipher[pos:], plain[pos:]
            steps.append({"cipher": c.hex(), "plain": p.hex(),
                          "parts": [x.hex() for x in sp.split(c, p)]})
        return {"name": name, "proto": proto, "steps": steps,
                "flush": [x.hex() for x in sp.flush()]}

    for label, proto, msgs in [("abridged", 0xEFEFEFEF, msgs_abr),
                               ("intermediate", 0xEEEEEEEE, msgs_int),
                               ("padded", 0xDDDDDDDD, msgs_pad)]:
        stream = b"".join(msgs)
        cases.append(run(f"{label}-whole", proto, stream, [len(stream)]))
        cases.append(run(f"{label}-chunks-7", proto, stream, [7] * 10000))
        cases.append(run(f"{label}-chunks-uneven", proto, stream, [1, 3, 2, 50, 5, 129, 1, 400, 17]))
        cases.append(run(f"{label}-incomplete-tail", proto, stream[:-3], [len(stream) - 3]))
        # zero length => splitter gives up and passes the rest through
        cases.append(run(f"{label}-zero-len-disables", proto, msgs[0],
                         [len(msgs[0]) + 4], garbage_tail=b"\x00\x00\x00\x00" + det_bytes("g", 20)))
    # unknown protocol: always pass-through after first chunk
    cases.append(run("unknown-proto", 0x12345678, det_bytes("u", 50), [20, 30]))
    return {"cases": cases}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=str(Path(__file__).resolve().parent.parent / "rust-core/tests/golden"))
    a = ap.parse_args()
    out = Path(a.out)
    out.mkdir(parents=True, exist_ok=True)
    for name, data in [("obf", gen_obf()), ("fake_tls", gen_fake_tls()), ("splitter", gen_splitter())]:
        (out / f"{name}.json").write_text(json.dumps(data, indent=1, sort_keys=True) + "\n")
        print("wrote", out / f"{name}.json")


if __name__ == "__main__":
    main()
