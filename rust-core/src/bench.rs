//! Relay-path integrity tests plus #[ignore]d benchmarks.
//! Run: cargo test --release --lib bench -- --ignored --nocapture --test-threads=1
use std::alloc::{GlobalAlloc, Layout, System};
use std::sync::atomic::{AtomicU64, Ordering::Relaxed};
use std::time::Instant;

use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::{TcpListener, TcpStream};

use crate::obf::{self, build_ctx, CryptoCtx};
use crate::proxy::bridge_ws;
use crate::util::{build_frame, mask_in_place, MsgSplitter, PROTO_INTERMEDIATE};
use crate::ws;

struct Counting;
static ALLOCS: AtomicU64 = AtomicU64::new(0);
static ABYTES: AtomicU64 = AtomicU64::new(0);

unsafe impl GlobalAlloc for Counting {
    unsafe fn alloc(&self, l: Layout) -> *mut u8 {
        ALLOCS.fetch_add(1, Relaxed);
        ABYTES.fetch_add(l.size() as u64, Relaxed);
        System.alloc(l)
    }
    unsafe fn dealloc(&self, p: *mut u8, l: Layout) {
        System.dealloc(p, l)
    }
    unsafe fn realloc(&self, p: *mut u8, l: Layout, n: usize) -> *mut u8 {
        ALLOCS.fetch_add(1, Relaxed);
        ABYTES.fetch_add(n as u64, Relaxed);
        System.realloc(p, l, n)
    }
}

#[global_allocator]
static A: Counting = Counting;

fn snap() -> (Instant, u64, u64) {
    (Instant::now(), ALLOCS.load(Relaxed), ABYTES.load(Relaxed))
}

fn report(name: &str, s: (Instant, u64, u64), bytes: u64, ops: u64) {
    let secs = s.0.elapsed().as_secs_f64();
    let allocs = ALLOCS.load(Relaxed) - s.1;
    let ab = ABYTES.load(Relaxed) - s.2;
    println!(
        "BENCH {name:<34} {:>8.1} MB/s  {:>7.2} allocs/op  {:>9.0} alloc-bytes/op  ({} ops, {:.2}s)",
        bytes as f64 / 1e6 / secs, allocs as f64 / ops as f64, ab as f64 / ops as f64, ops, secs
    );
}

fn ctx_pair() -> (CryptoCtx, CryptoCtx) {
    let secret = [7u8; 16];
    let mut pk = [0u8; 48];
    for (i, b) in pk.iter_mut().enumerate() {
        *b = (i * 7 + 3) as u8;
    }
    let init = obf::generate_relay_init(obf::TAG_INTERMEDIATE, 2);
    (build_ctx(&pk, &secret, &init), build_ctx(&pk, &secret, &init))
}

async fn tcp_pair() -> (TcpStream, TcpStream) {
    let l = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let c = TcpStream::connect(l.local_addr().unwrap()).await.unwrap();
    let (s, _) = l.accept().await.unwrap();
    c.set_nodelay(true).unwrap();
    s.set_nodelay(true).unwrap();
    (c, s)
}

fn packet(len: usize, seed: u8) -> Vec<u8> {
    let mut p = (len as u32).to_le_bytes().to_vec();
    p.extend((0..len).map(|i| (i as u8).wrapping_mul(31).wrapping_add(seed)));
    p
}

/// Reads one WebSocket frame (masked or not) and returns its unmasked payload.
async fn read_frame(s: &mut TcpStream) -> Option<Vec<u8>> {
    let mut h = [0u8; 2];
    s.read_exact(&mut h).await.ok()?;
    let mut len = (h[1] & 0x7f) as usize;
    if len == 126 {
        let mut b = [0u8; 2];
        s.read_exact(&mut b).await.ok()?;
        len = u16::from_be_bytes(b) as usize;
    } else if len == 127 {
        let mut b = [0u8; 8];
        s.read_exact(&mut b).await.ok()?;
        len = u64::from_be_bytes(b) as usize;
    }
    let mut mask = [0u8; 4];
    if h[1] & 0x80 != 0 {
        s.read_exact(&mut mask).await.ok()?;
    }
    let mut p = vec![0u8; len];
    s.read_exact(&mut p).await.ok()?;
    if h[1] & 0x80 != 0 {
        mask_in_place(&mut p, mask);
    }
    Some(p)
}

fn server_frame(payload: &[u8]) -> Vec<u8> {
    let mut f = vec![0x82];
    if payload.len() < 126 {
        f.push(payload.len() as u8);
    } else if payload.len() < 65536 {
        f.push(126);
        f.extend_from_slice(&(payload.len() as u16).to_be_bytes());
    } else {
        f.push(127);
        f.extend_from_slice(&(payload.len() as u64).to_be_bytes());
    }
    f.extend_from_slice(payload);
    f
}

struct Rig {
    client: TcpStream,
    upstream: TcpStream,
    b: CryptoCtx,
    task: tokio::task::JoinHandle<()>,
}

async fn rig(splitter: bool) -> Rig {
    let (client, bridge_client) = tcp_pair().await;
    let (bridge_up, upstream) = tcp_pair().await;
    let conn = ws::from_stream(Box::new(bridge_up));
    let (a, b) = ctx_pair();
    let sp = splitter.then(|| MsgSplitter::new(PROTO_INTERMEDIATE));
    let task = tokio::spawn(async move {
        bridge_ws(Box::new(bridge_client), conn, a, sp, "bench", 2, false).await;
    });
    Rig { client, upstream, b, task }
}

#[tokio::test]
async fn relay_integrity_up_and_down() {
    for splitter in [true, false] {
        let Rig { mut client, mut upstream, mut b, task } = rig(splitter).await;
        // ---- up: client -> upstream
        let sizes = [8usize, 12, 100, 1000, 5000, 20000, 4, 65536, 300];
        let pkts: Vec<Vec<u8>> = sizes.iter().enumerate().map(|(i, &n)| packet(n, i as u8)).collect();
        let mut wire: Vec<u8> = pkts.concat();
        let total = wire.len();
        b.clt_dec.apply(&mut wire);
        let w = tokio::spawn(async move {
            for c in wire.chunks(9000) {
                client.write_all(c).await.unwrap();
            }
            client
        });
        let mut got = Vec::new();
        let mut frames = Vec::new();
        while got.len() < total {
            let mut f = read_frame(&mut upstream).await.expect("frame");
            frames.push(f.len());
            b.tg_enc.apply(&mut f);
            got.extend_from_slice(&f);
        }
        assert_eq!(got, pkts.concat(), "up stream corrupted (splitter={splitter})");
        if splitter {
            let want: Vec<usize> = pkts.iter().map(|p| p.len()).collect();
            assert_eq!(frames, want, "each MTProto packet must be its own frame");
        }
        let mut client = w.await.unwrap();
        // ---- down: upstream -> client
        let mut plain = Vec::new();
        let msgs: Vec<Vec<u8>> = [5usize, 1000, 16384, 70000, 33, 200000].iter().map(|&n| packet(n, 9)).collect();
        for m in &msgs {
            plain.extend_from_slice(m);
        }
        let mut enc = plain.clone();
        b.tg_dec.apply(&mut enc);
        let mut off = 0;
        let mut out = Vec::new();
        for m in &msgs {
            out.extend_from_slice(&server_frame(&enc[off..off + m.len()]));
            off += m.len();
        }
        let w = tokio::spawn(async move {
            for c in out.chunks(7000) {
                upstream.write_all(c).await.unwrap();
            }
            upstream
        });
        let mut got = vec![0u8; plain.len()];
        client.read_exact(&mut got).await.unwrap();
        b.clt_enc.apply(&mut got);
        assert_eq!(got, plain, "down stream corrupted (splitter={splitter})");
        let _ = w.await.unwrap();
        task.abort();
    }
}

#[tokio::test]
async fn fake_tls_roundtrip_odd_sizes() {
    use crate::fake_tls::FakeTlsStream;
    let (c, s) = tcp_pair().await;
    let (mut w, mut r) = (FakeTlsStream::new(c), FakeTlsStream::new(s));
    let data: Vec<u8> = (0..400_000u32).map(|i| (i * 7) as u8).collect();
    let d2 = data.clone();
    let wt = tokio::spawn(async move {
        let mut off = 0;
        for sz in [1usize, 5, 16384, 16385, 70000, 3, 65536, 100000].iter().cycle() {
            if off >= d2.len() { break; }
            let n = (*sz).min(d2.len() - off);
            w.write_all(&d2[off..off + n]).await.unwrap();
            off += n;
        }
        w.flush().await.unwrap();
        w
    });
    let mut got = vec![0u8; data.len()];
    let mut off = 0;
    while off < got.len() {
        let n = r.read(&mut got[off..(off + 9999).min(data.len())]).await.unwrap();
        assert!(n > 0);
        off += n;
    }
    assert_eq!(got, data);
    let _ = wt.await;
}

// ---- benchmarks ------------------------------------------------------------------------------

#[test]
#[ignore]
fn bench_micro() {
    // AES-CTR
    let (mut a, _) = ctx_pair();
    let mut buf = vec![0xabu8; 65536];
    let s = snap();
    for _ in 0..8192 {
        a.clt_dec.apply(&mut buf);
    }
    report("ctr apply 64KiB", s, 8192 * 65536, 8192);
    // WS masking
    let s = snap();
    for i in 0..16384u32 {
        mask_in_place(&mut buf, i.to_le_bytes());
    }
    report("mask_in_place 64KiB", s, 16384 * 65536, 16384);
    // frame build (allocating)
    let s = snap();
    let mut n = 0;
    for i in 0..16384u32 {
        n += build_frame(0x2, &buf[..16384], i.to_le_bytes()).len();
    }
    std::hint::black_box(n);
    report("build_frame 16KiB (alloc)", s, 16384 * 16384, 16384);
    // splitter legacy API
    let pkt = packet(1024, 1);
    let chunk: Vec<u8> = pkt.iter().cycle().take(pkt.len() * 32).cloned().collect();
    let mut sp = MsgSplitter::new(PROTO_INTERMEDIATE);
    let s = snap();
    let mut parts_n = 0;
    for _ in 0..8192 {
        let parts = sp.split(&chunk, &chunk);
        parts_n += parts.len();
        for p in &parts {
            std::hint::black_box(build_frame(0x2, p, [1, 2, 3, 4]));
        }
    }
    std::hint::black_box(parts_n);
    report("split+frame 32x1KiB (legacy)", s, 8192 * chunk.len() as u64, 8192);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 2)]
#[ignore]
async fn bench_fake_tls() {
    use crate::fake_tls::FakeTlsStream;
    let total: usize = 128 << 20;
    for write_size in [16384usize, 65536] {
        let (c, s) = tcp_pair().await;
        let (mut w, mut r) = (FakeTlsStream::new(c), FakeTlsStream::new(s));
        let st = snap();
        let wt = tokio::spawn(async move {
            let buf = vec![0x5au8; write_size];
            let mut left = total;
            while left > 0 {
                let n = left.min(buf.len());
                w.write_all(&buf[..n]).await.unwrap();
                left -= n;
            }
            w.flush().await.unwrap();
            w
        });
        let mut buf = vec![0u8; 65536];
        let mut got = 0usize;
        let mut reads = 0u64;
        while got < total {
            let n = r.read(&mut buf).await.unwrap();
            assert!(n > 0);
            got += n;
            reads += 1;
        }
        report(&format!("fake_tls loopback w={write_size}"), st, total as u64, reads);
        let _ = wt.await;
    }
}

#[tokio::test(flavor = "multi_thread", worker_threads = 2)]
#[ignore]
async fn bench_relay_ws() {
    let total: usize = 64 << 20;
    // ---- up
    for (name, splitter, pkt_len) in [("up split 1KiB pkts", true, 1024usize), ("up nosplit 1KiB pkts", false, 1024), ("up split 16KiB pkts", true, 16384)] {
        let Rig { mut client, mut upstream, mut b, task } = rig(splitter).await;
        let pk = packet(pkt_len, 3);
        let per = (32768 / pk.len()).max(1);
        let tmpl: Vec<u8> = pk.iter().cycle().take(pk.len() * per).cloned().collect();
        let writes = total / tmpl.len();
        let st = snap();
        let wt = tokio::spawn(async move {
            let mut buf = tmpl.clone();
            for _ in 0..writes {
                buf.copy_from_slice(&tmpl);
                b.clt_dec.apply(&mut buf);
                client.write_all(&buf).await.unwrap();
            }
            client
        });
        let want = writes * 32768.min(per * pk.len());
        let want = want.max(writes * per * pk.len());
        let mut acc: Vec<u8> = Vec::new();
        let mut rbuf = vec![0u8; 131072];
        let mut payload = 0usize;
        while payload < want {
            let n = upstream.read(&mut rbuf).await.unwrap();
            assert!(n > 0);
            acc.extend_from_slice(&rbuf[..n]);
            let mut p = 0;
            loop {
                if acc.len() - p < 2 { break; }
                let l7 = (acc[p + 1] & 0x7f) as usize;
                let (len, hdr) = match l7 {
                    126 => { if acc.len() - p < 4 { break; } (u16::from_be_bytes([acc[p + 2], acc[p + 3]]) as usize, 4) }
                    127 => { if acc.len() - p < 10 { break; } (u64::from_be_bytes(acc[p + 2..p + 10].try_into().unwrap()) as usize, 10) }
                    l => (l, 2),
                };
                let hdr = hdr + 4;
                if acc.len() - p < hdr + len { break; }
                payload += len;
                p += hdr + len;
            }
            acc.drain(..p);
        }
        report(name, st, want as u64, writes as u64);
        task.abort();
        let _ = wt.await;
    }
    // ---- down
    for (name, msg) in [("down 16KiB msgs", 16384usize), ("down 1KiB msgs", 1024)] {
        let Rig { mut client, mut upstream, mut b, task } = rig(true).await;
        let n_msgs = if msg == 1024 { 16384 } else { total / msg };
        let st = snap();
        let wt = tokio::spawn(async move {
            let mut m = vec![0x77u8; msg];
            let mut out = Vec::new();
            for _ in 0..n_msgs {
                b.tg_dec.apply(&mut m);
                out.clear();
                out.extend_from_slice(&server_frame(&m));
                upstream.write_all(&out).await.unwrap();
            }
            upstream
        });
        let want = n_msgs * msg;
        let mut buf = vec![0u8; 65536];
        let mut got = 0;
        while got < want {
            let n = client.read(&mut buf).await.unwrap();
            assert!(n > 0);
            got += n;
        }
        report(name, st, want as u64, n_msgs as u64);
        task.abort();
        let _ = wt.await;
    }
}
