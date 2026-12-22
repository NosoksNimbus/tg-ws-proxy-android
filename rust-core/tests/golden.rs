//! Golden-vector tests: Rust output must equal the original Python implementation byte for byte.
//! Vectors are produced by `scripts/gen_golden.py` into `tests/golden/*.json`.

use std::path::PathBuf;
use std::sync::Mutex;
use std::time::{SystemTime, UNIX_EPOCH};

use hmac::{Hmac, KeyInit, Mac};
use serde_json::Value;
use sha2::Sha256;
use tgws_core::fake_tls::{build_server_hello, set_profiled_len, verify_client_hello};
use tgws_core::obf::{build_ctx, try_handshake, Ctr};
use tgws_core::util::MsgSplitter;

fn load(name: &str) -> Value {
    let p = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("tests/golden").join(name);
    serde_json::from_str(&std::fs::read_to_string(&p).unwrap_or_else(|e| panic!("{p:?}: {e}"))).unwrap()
}

fn hx(v: &Value) -> Vec<u8> {
    let s = v.as_str().expect("hex string");
    assert!(s.len().is_multiple_of(2));
    (0..s.len()).step_by(2).map(|i| u8::from_str_radix(&s[i..i + 2], 16).unwrap()).collect()
}

fn arr<const N: usize>(v: &Value) -> [u8; N] {
    hx(v).try_into().unwrap_or_else(|_| panic!("expected {N} bytes"))
}

fn ks(c: &mut Ctr, n: usize) -> Vec<u8> {
    let mut b = vec![0u8; n];
    c.apply(&mut b);
    b
}

fn hmac(secret: &[u8], parts: &[&[u8]]) -> [u8; 32] {
    let mut m = <Hmac<Sha256> as KeyInit>::new_from_slice(secret).unwrap();
    for p in parts {
        m.update(p);
    }
    m.finalize().into_bytes().into()
}

#[test]
fn obf_handshake_and_keystreams() {
    let g = load("obf.json");
    for (i, c) in g["cases"].as_array().unwrap().iter().enumerate() {
        let secret: [u8; 16] = arr(&c["secret"]);
        let init: [u8; 64] = arr(&c["client_init"]);
        let hs = try_handshake(&init, &secret).unwrap_or_else(|| panic!("case {i}: handshake rejected"));
        assert_eq!(hs.dc as u64, c["dc"].as_u64().unwrap(), "case {i} dc");
        assert_eq!(hs.media, c["media"].as_bool().unwrap(), "case {i} media");
        assert_eq!(hs.tag.to_vec(), hx(&c["tag"]), "case {i} tag");
        assert_eq!(hs.prekey_iv.to_vec(), hx(&c["prekey_iv"]), "case {i} prekey_iv");

        let relay: [u8; 64] = arr(&c["relay_init"]);
        let mut ctx = build_ctx(&hs.prekey_iv, &secret, &relay);
        let n = c["keystream_len"].as_u64().unwrap() as usize;
        assert_eq!(ks(&mut ctx.clt_dec, n), hx(&c["clt_dec_ks"]), "case {i} clt_dec");
        assert_eq!(ks(&mut ctx.clt_enc, n), hx(&c["clt_enc_ks"]), "case {i} clt_enc");
        assert_eq!(ks(&mut ctx.tg_enc, n), hx(&c["tg_enc_ks"]), "case {i} tg_enc");
        assert_eq!(ks(&mut ctx.tg_dec, n), hx(&c["tg_dec_ks"]), "case {i} tg_dec");
    }
    for r in g["rejected"].as_array().unwrap() {
        let secret: [u8; 16] = arr(&r["secret"]);
        let init: [u8; 64] = arr(&r["client_init"]);
        assert_eq!(try_handshake(&init, &secret).is_some(), r["accepted"].as_bool().unwrap());
    }
}

fn now() -> u32 {
    SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs() as u32
}

/// The HMAC does not cover the random field, so the timestamp (last 4 random bytes, XOR the
/// HMAC tail) can be re-stamped to "now" without changing the Python-produced HMAC.
fn restamp(hello: &mut [u8], expected: &[u8], ts: u32) {
    let t = ts.to_le_bytes();
    for i in 0..4 {
        hello[11 + 28 + i] = t[i] ^ expected[28 + i];
    }
}

#[test]
fn fake_tls_client_hello_hmac_and_timestamp() {
    let g = load("fake_tls.json");
    for c in g["client_hello"].as_array().unwrap() {
        let name = c["name"].as_str().unwrap();
        let secret: [u8; 16] = arr(&c["secret"]);
        let expected = hx(&c["hmac_expected"]);
        let orig = hx(&c["client_hello"]);

        // 1. our HMAC primitive over (prefix | zeros | suffix) equals Python's digest
        let zero = [0u8; 32];
        let ours = hmac(&secret, &[&orig[..11], &zero, &orig[43..]]);
        assert_eq!(ours.to_vec(), expected, "{name}: hmac");
        // 2. Python's timestamp encoding matches the XOR scheme
        let ts = c["timestamp"].as_u64().unwrap() as u32;
        let rnd = hx(&c["random"]);
        assert_eq!(&rnd[..28], &expected[..28], "{name}: random head");
        for i in 0..4 {
            assert_eq!(rnd[28 + i] ^ expected[28 + i], ts.to_le_bytes()[i], "{name}: ts xor");
        }
        // 3. Python's (stale) timestamp is outside the tolerance now -> rejected by Rust
        assert!(verify_client_hello(&orig, &secret).is_none(), "{name}: stale ts must be rejected");
        // 4. re-stamped with the current time -> accepted, same random/session id semantics
        let mut fresh = orig.clone();
        restamp(&mut fresh, &expected, now());
        let h = verify_client_hello(&fresh, &secret).unwrap_or_else(|| panic!("{name}: fresh hello rejected"));
        assert_eq!(&h.random[..28], &rnd[..28], "{name}: random head");
        assert_eq!(h.session_id, hx(&c["session_id"]), "{name}: session id");
        // 5. wrong secret rejected
        let mut other = secret;
        other[0] ^= 1;
        assert!(verify_client_hello(&fresh, &other).is_none());
    }
    for r in g["client_hello_rejected"].as_array().unwrap() {
        let secret: [u8; 16] = arr(&r["secret"]);
        // Python rejected these at its fixed "now"; none of them may be accepted by Rust either
        // (the "stale" one is 10000 s before 2023, so also stale today).
        assert!(!r["accepted"].as_bool().unwrap());
        assert!(verify_client_hello(&hx(&r["client_hello"]), &secret).is_none(), "{}", r["name"]);
    }
}

// build_server_hello reads a process-global profiled length; serialize.
static PROFILE_LOCK: Mutex<()> = Mutex::new(());

#[test]
fn fake_tls_server_hello_matches_python() {
    let _g = PROFILE_LOCK.lock().unwrap_or_else(|p| p.into_inner());
    let g = load("fake_tls.json");
    let chs = g["client_hello"].as_array().unwrap();
    for (c, s) in chs.iter().zip(g["server_hello"].as_array().unwrap()) {
        let name = s["name"].as_str().unwrap();
        assert_eq!(c["name"], s["name"]);
        let secret: [u8; 16] = arr(&s["secret"]);
        let mut ch = hx(&s["client_hello"]);
        restamp(&mut ch, &hx(&c["hmac_expected"]), now());
        let hello = verify_client_hello(&ch, &secret).unwrap_or_else(|| panic!("{name}: hello rejected"));

        let alen = s["appdata_len"].as_u64().unwrap() as usize;
        set_profiled_len(Some(alen));
        let rust = build_server_hello(&secret, &hello);
        set_profiled_len(None);
        let py = hx(&s["server_hello"]);

        assert_eq!(rust.len(), py.len(), "{name}: length");
        let kx_off = s["kx_off"].as_u64().unwrap() as usize;
        let kx_len = s["kx_len"].as_u64().unwrap() as usize;
        let app_off = s["app_off"].as_u64().unwrap() as usize;
        // Everything except the server random, the key-exchange bytes and the app-data junk
        // is deterministic and must match byte for byte (suite, session id, extensions, lengths).
        let random_regions = [(11, 43), (kx_off, kx_off + kx_len), (app_off, rust.len())];
        let mut ndet = 0;
        for i in 0..py.len() {
            if random_regions.iter().any(|&(a, b)| i >= a && i < b) {
                continue;
            }
            ndet += 1;
            assert_eq!(rust[i], py[i], "{name}: byte {i} differs");
        }
        assert!(ndet > 60);
        // The authentication random: HMAC(secret, client_random | response with zeroed random).
        // Recompute for both outputs with an independent HMAC and compare to the embedded value.
        let py_random = hx(&c["random"]);
        for (label, resp, rnd) in [("rust", &rust, &hello.random[..]), ("python", &py, &py_random[..])] {
            let mut z = resp.clone();
            z[11..43].fill(0);
            let want = hmac(&secret, &[rnd, &z]);
            assert_eq!(&resp[11..43], &want[..], "{name}: {label} server random");
        }
        assert_eq!(hx(&s["server_random"]), py[11..43].to_vec());
    }
}

#[test]
fn msg_splitter_matches_python() {
    let g = load("splitter.json");
    for c in g["cases"].as_array().unwrap() {
        let name = c["name"].as_str().unwrap();
        let mut sp = MsgSplitter::new(c["proto"].as_u64().unwrap() as u32);
        for (i, st) in c["steps"].as_array().unwrap().iter().enumerate() {
            let parts = sp.split(&hx(&st["cipher"]), &hx(&st["plain"]));
            let want: Vec<Vec<u8>> = st["parts"].as_array().unwrap().iter().map(hx).collect();
            assert_eq!(parts, want, "{name}: step {i}");
        }
        let flush = sp.flush();
        let want: Vec<Vec<u8>> = c["flush"].as_array().unwrap().iter().map(hx).collect();
        assert_eq!(flush, want, "{name}: flush");
    }
}
