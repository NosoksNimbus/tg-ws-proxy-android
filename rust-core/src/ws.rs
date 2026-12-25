//! Minimal WebSocket client (RFC 6455, binary frames) over TCP, TLS or fronted TLS.
use std::pin::Pin;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, OnceLock};
use std::task::{Context, Poll};
use std::time::Duration;

use tokio::io::{AsyncRead, AsyncReadExt, AsyncWrite, AsyncWriteExt, ReadHalf, WriteHalf};
use tokio::net::TcpStream;
use tokio::sync::Mutex;
use tokio::time::timeout;
use tokio_rustls::rustls::client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier};
use tokio_rustls::rustls::crypto::{ring, verify_tls12_signature, verify_tls13_signature, CryptoProvider};
use tokio_rustls::rustls::pki_types::{CertificateDer, ServerName, UnixTime};
use tokio_rustls::rustls::{ClientConfig, DigitallySignedStruct, Error as TlsError, RootCertStore, SignatureScheme};
use tokio_rustls::TlsConnector;

use crate::util::{build_frame_into, mask_in_place};

pub trait Io: AsyncRead + AsyncWrite + Unpin + Send {}
impl<T: AsyncRead + AsyncWrite + Unpin + Send> Io for T {}
pub type Stream = Box<dyn Io>;


static TLS_FRAGMENT: AtomicBool = AtomicBool::new(false);

/// Enables splitting of the first TLS record (ClientHello) into small TCP segments.
/// Helps against DPI that matches the SNI inside a single packet.
pub fn set_tls_fragment(on: bool) {
    TLS_FRAGMENT.store(on, Ordering::Relaxed);
}

/// Caps of the first writes on a fresh connection: the ClientHello leaves in 4 pieces,
/// so the SNI never sits whole inside one segment.
const FRAG_CAPS: [usize; 3] = [1, 5, 24];

/// TcpStream that fragments the first TLS handshake write when `TLS_FRAGMENT` is on.
pub struct FragTcp {
    inner: TcpStream,
    sent: usize,
    active: bool,
}

impl FragTcp {
    pub fn new(inner: TcpStream) -> Self {
        let _ = inner.set_nodelay(true);
        Self { inner, sent: 0, active: TLS_FRAGMENT.load(Ordering::Relaxed) }
    }
}

impl AsyncRead for FragTcp {
    fn poll_read(mut self: Pin<&mut Self>, cx: &mut Context<'_>, buf: &mut tokio::io::ReadBuf<'_>) -> Poll<std::io::Result<()>> {
        Pin::new(&mut self.inner).poll_read(cx, buf)
    }
}

impl AsyncWrite for FragTcp {
    fn poll_write(mut self: Pin<&mut Self>, cx: &mut Context<'_>, data: &[u8]) -> Poll<std::io::Result<usize>> {
        if self.active && self.sent < FRAG_CAPS.len() {
            // only fragment a real TLS handshake record (0x16 = handshake)
            if self.sent == 0 && data.first() != Some(&0x16) {
                self.active = false;
            } else {
                let cap = FRAG_CAPS[self.sent];
                let n = data.len().min(cap);
                let r = Pin::new(&mut self.inner).poll_write(cx, &data[..n]);
                if let Poll::Ready(Ok(w)) = &r {
                    if *w > 0 {
                        self.sent += 1;
                    }
                }
                return r;
            }
        }
        Pin::new(&mut self.inner).poll_write(cx, data)
    }
    fn poll_flush(mut self: Pin<&mut Self>, cx: &mut Context<'_>) -> Poll<std::io::Result<()>> {
        Pin::new(&mut self.inner).poll_flush(cx)
    }
    fn poll_shutdown(mut self: Pin<&mut Self>, cx: &mut Context<'_>) -> Poll<std::io::Result<()>> {
        Pin::new(&mut self.inner).poll_shutdown(cx)
    }
}

const MAX_MESSAGE: u64 = 4 * 1024 * 1024;
/// Cap of an https_get response body.
const MAX_HTTP_BODY: usize = 1024 * 1024;

/// Short human-readable failure ("timeout", "HTTP 403 ...", OS error text).
#[derive(Debug, Clone)]
pub struct WsError(pub String);

impl std::fmt::Display for WsError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str(&self.0)
    }
}

impl WsError {
    pub fn timeout() -> Self {
        WsError("timeout".into())
    }
    pub fn io(e: std::io::Error) -> Self {
        let s = e.to_string();
        // "Connection refused (os error 111)" -> "Connection refused"
        WsError(s.split(" (os error").next().unwrap_or(&s).to_string())
    }
}

// ---- TLS ----------------------------------------------------------------------------------

#[derive(Debug)]
struct NoVerify(Arc<CryptoProvider>);

impl ServerCertVerifier for NoVerify {
    fn verify_server_cert(
        &self, _: &CertificateDer<'_>, _: &[CertificateDer<'_>], _: &ServerName<'_>, _: &[u8], _: UnixTime,
    ) -> Result<ServerCertVerified, TlsError> {
        Ok(ServerCertVerified::assertion())
    }
    fn verify_tls12_signature(
        &self, m: &[u8], c: &CertificateDer<'_>, d: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, TlsError> {
        verify_tls12_signature(m, c, d, &self.0.signature_verification_algorithms)
    }
    fn verify_tls13_signature(
        &self, m: &[u8], c: &CertificateDer<'_>, d: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, TlsError> {
        verify_tls13_signature(m, c, d, &self.0.signature_verification_algorithms)
    }
    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        self.0.signature_verification_algorithms.supported_schemes()
    }
}

// The one place that names the ring provider. rustls 0.23.48+ marks it deprecated (no
// post-quantum key exchange, irrelevant for the endpoints we talk to) and has no other public
// way to build it: `ClientConfig::builder()` is deprecated too, and switching to aws-lc-rs
// would change the handshake on the wire and the Android build.
#[allow(deprecated)]
pub(crate) fn provider() -> Arc<CryptoProvider> {
    static P: OnceLock<Arc<CryptoProvider>> = OnceLock::new();
    P.get_or_init(|| Arc::new(ring::default_provider())).clone()
}

fn tls_verified() -> Arc<ClientConfig> {
    static C: OnceLock<Arc<ClientConfig>> = OnceLock::new();
    C.get_or_init(|| {
        let mut roots = RootCertStore::empty();
        roots.extend(webpki_roots::TLS_SERVER_ROOTS.iter().cloned());
        Arc::new(
            ClientConfig::builder_with_provider(provider())
                .with_safe_default_protocol_versions()
                .expect("tls versions")
                .with_root_certificates(roots)
                .with_no_client_auth(),
        )
    })
    .clone()
}

/// Domain fronting: the SNI differs from the real host, so the certificate cannot match.
fn tls_unverified() -> Arc<ClientConfig> {
    static C: OnceLock<Arc<ClientConfig>> = OnceLock::new();
    C.get_or_init(|| {
        Arc::new(
            ClientConfig::builder_with_provider(provider())
                .with_safe_default_protocol_versions()
                .expect("tls versions")
                .dangerous()
                .with_custom_certificate_verifier(Arc::new(NoVerify(provider())))
                .with_no_client_auth(),
        )
    })
    .clone()
}

/// TLS 1.3-only client config (no certificate checks): used only to build a probe ClientHello.
pub fn tls13_probe_config() -> Arc<ClientConfig> {
    Arc::new(
        ClientConfig::builder_with_provider(provider())
            .with_protocol_versions(&[&tokio_rustls::rustls::version::TLS13])
            .expect("tls13")
            .dangerous()
            .with_custom_certificate_verifier(Arc::new(NoVerify(provider())))
            .with_no_client_auth(),
    )
}

/// Minimal HTTPS GET (HTTP/1.1, Connection: close) returning the body of a 200 response.
pub async fn https_get(host: &str, path: &str, tmo: Duration) -> Result<String, WsError> {
    let run = async {
        let tcp = TcpStream::connect((host, 443)).await.map_err(WsError::io)?;
        let name = ServerName::try_from(host.to_string()).map_err(|e| WsError(e.to_string()))?;
        let mut tls = TlsConnector::from(tls_verified()).connect(name, FragTcp::new(tcp)).await.map_err(WsError::io)?;
        let req = format!("GET {path} HTTP/1.1\r\nHost: {host}\r\nUser-Agent: tg-ws-proxy\r\nConnection: close\r\n\r\n");
        tls.write_all(req.as_bytes()).await.map_err(WsError::io)?;
        let mut raw = Vec::new();
        (&mut tls).take((MAX_HTTP_BODY + 64 * 1024) as u64).read_to_end(&mut raw).await.map_err(WsError::io)?;
        parse_http_response(&raw, MAX_HTTP_BODY)
    };
    timeout(tmo, run).await.unwrap_or(Err(WsError::timeout()))
}

/// Parses a complete HTTP/1.1 response: 200 only, de-chunks if needed, caps the body at `max`.
fn parse_http_response(raw: &[u8], max: usize) -> Result<String, WsError> {
    let pos = raw.windows(4).position(|w| w == b"\r\n\r\n").ok_or_else(|| WsError("bad response".into()))?;
    let (head, body) = (&raw[..pos], &raw[pos + 4..]);
    let head_text = String::from_utf8_lossy(head);
    if !head_text.starts_with("HTTP/1.1 200") {
        return Err(WsError(format!("HTTP {}", head_text.lines().next().unwrap_or(""))));
    }
    let body = if head_text.to_ascii_lowercase().contains("transfer-encoding: chunked") {
        dechunk(body, max)?
    } else if body.len() > max {
        return Err(WsError("response too large".into()));
    } else {
        body.to_vec()
    };
    Ok(String::from_utf8_lossy(&body).into_owned())
}

/// De-chunks a chunked body (chunk extensions ignored, trailers ignored). Pure, works on bytes.
fn dechunk(mut rest: &[u8], max: usize) -> Result<Vec<u8>, WsError> {
    let mut out = Vec::new();
    loop {
        let eol = rest.windows(2).position(|w| w == b"\r\n").ok_or_else(|| WsError("bad chunked body".into()))?;
        let line = &rest[..eol];
        let size = line.split(|&b| b == b';').next().unwrap_or(&[]);
        let size = std::str::from_utf8(size).map_err(|_| WsError("bad chunk size".into()))?.trim();
        let n = usize::from_str_radix(size, 16).map_err(|_| WsError("bad chunk size".into()))?;
        let after = &rest[eol + 2..];
        if n == 0 {
            return Ok(out);
        }
        if n > max || out.len() + n > max {
            return Err(WsError("response too large".into()));
        }
        if after.len() < n {
            return Err(WsError("truncated chunked body".into()));
        }
        out.extend_from_slice(&after[..n]);
        rest = after[n..].strip_prefix(b"\r\n").unwrap_or(&after[n..]);
    }
}

// ---- connection -------------------------------------------------------------------------------

/// Write half plus a reusable frame buffer (frames are built under the lock, no per-send alloc).
struct WriterState {
    w: WriteHalf<Stream>,
    buf: Vec<u8>,
}

/// A frame buffer that grew past this is released after the send instead of kept per session.
const KEEP_FRAME_BUF: usize = 128 * 1024;

#[derive(Clone)]
pub struct WsWriter {
    inner: Arc<Mutex<WriterState>>,
}

pub struct WsReader {
    r: ReadHalf<Stream>,
    w: WsWriter,
}

pub struct WsConn {
    pub r: WsReader,
    pub w: WsWriter,
    /// How long TCP + TLS + upgrade took when this socket was opened.
    pub connect_ms: u32,
}

/// Opens TCP to `host` (name or IP), optionally TLS (`sni` set = fronting, no cert check),
/// and performs the WebSocket upgrade for `path` with `Host: domain`.
pub async fn connect(
    host: &str, domain: &str, tmo: Duration, path: &str, sni: Option<&str>, secure: bool,
) -> Result<WsConn, WsError> {
    let t0 = std::time::Instant::now();
    let setup = async {
        let port = if secure { 443 } else { 80 };
        let tcp = TcpStream::connect((host, port)).await.map_err(WsError::io)?;
        let _ = tcp.set_nodelay(true);
        crate::util::enable_keepalive(&tcp);
        let mut stream: Stream = if secure {
            let name = sni.unwrap_or(domain).to_string();
            let sn = ServerName::try_from(name).map_err(|e| WsError(format!("bad server name: {e}")))?;
            let cfg = if sni.is_some() { tls_unverified() } else { tls_verified() };
            let tls = TlsConnector::from(cfg).connect(sn, FragTcp::new(tcp)).await.map_err(WsError::io)?;
            let b: Stream = Box::new(tls);
            b
        } else {
            let b: Stream = Box::new(tcp);
            b
        };

        let key = {
            use base64::Engine;
            let k: [u8; 16] = rand::random();
            base64::engine::general_purpose::STANDARD.encode(k)
        };
        let req = format!(
            "GET {path} HTTP/1.1\r\nHost: {domain}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n\
             Sec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: binary\r\n\r\n"
        );
        stream.write_all(req.as_bytes()).await.map_err(WsError::io)?;
        stream.flush().await.map_err(WsError::io)?;

        let mut head: Vec<u8> = Vec::with_capacity(256);
        loop {
            let b = stream.read_u8().await.map_err(|e| {
                if e.kind() == std::io::ErrorKind::UnexpectedEof { WsError("empty response".into()) } else { WsError::io(e) }
            })?;
            head.push(b);
            if head.ends_with(b"\r\n\r\n") || head.ends_with(b"\n\n") {
                break;
            }
            if head.len() > 16 * 1024 {
                return Err(WsError("response headers too large".into()));
            }
        }
        let text = String::from_utf8_lossy(&head);
        let first = text.lines().next().unwrap_or("").trim().to_string();
        let code: u16 = first.split(' ').nth(1).and_then(|c| c.parse().ok()).unwrap_or(0);
        if code != 101 {
            return Err(WsError(if first.is_empty() { "empty response".into() } else { format!("HTTP {code}: {first}") }));
        }
        Ok::<Stream, WsError>(stream)
    };
    let stream = timeout(tmo.min(Duration::from_secs(10)), setup).await.map_err(|_| WsError::timeout())??;
    let (r, w) = tokio::io::split(stream);
    let w = WsWriter::new(w);
    Ok(WsConn { r: WsReader { r, w: w.clone() }, w, connect_ms: t0.elapsed().as_millis().min(u32::MAX as u128) as u32 })
}

/// Test helper: wraps an already-upgraded stream.
#[cfg(test)]
pub(crate) fn from_stream(stream: Stream) -> WsConn {
    let (r, w) = tokio::io::split(stream);
    let w = WsWriter::new(w);
    WsConn { r: WsReader { r, w: w.clone() }, w, connect_ms: 0 }
}

impl WsWriter {
    fn new(w: WriteHalf<Stream>) -> Self {
        WsWriter { inner: Arc::new(Mutex::new(WriterState { w, buf: Vec::new() })) }
    }

    pub async fn send(&self, data: &[u8]) -> std::io::Result<()> {
        self.send_with(|out| build_frame_into(out, 0x2, data, rand::random())).await
    }

    /// Lets `fill` append ready-made frames to the shared buffer, then writes them in one go.
    /// An empty buffer writes nothing.
    pub async fn send_with(&self, fill: impl FnOnce(&mut Vec<u8>)) -> std::io::Result<()> {
        let mut g = self.inner.lock().await;
        let st = &mut *g;
        st.buf.clear();
        fill(&mut st.buf);
        if st.buf.is_empty() {
            return Ok(());
        }
        let r = async {
            st.w.write_all(&st.buf).await?;
            st.w.flush().await
        }
        .await;
        if st.buf.capacity() > KEEP_FRAME_BUF {
            st.buf = Vec::new();
        }
        r
    }

    pub async fn send_batch(&self, parts: &[Vec<u8>]) -> std::io::Result<()> {
        self.send_with(|out| {
            for p in parts {
                build_frame_into(out, 0x2, p, rand::random());
            }
        })
        .await
    }

    async fn control(&self, op: u8, payload: &[u8]) -> std::io::Result<()> {
        self.send_with(|out| build_frame_into(out, op, payload, rand::random())).await
    }

    pub async fn close(&self) {
        let _ = timeout(Duration::from_secs(2), async {
            let _ = self.control(0x8, &[]).await;
            let mut g = self.inner.lock().await;
            let _ = g.w.shutdown().await;
        })
        .await;
    }
}

impl WsConn {
    /// False when the peer already closed/reset the socket or sent anything while it sat idle.
    pub fn is_alive(&mut self) -> bool {
        self.r.is_alive()
    }
}

#[cfg(test)]
impl WsConn {
    /// A socket with no handshake, for pool tests.
    pub(crate) fn idle_for_test(stream: Stream) -> WsConn {
        let (r, w) = tokio::io::split(stream);
        let w = WsWriter::new(w);
        WsConn { r: WsReader { r, w: w.clone() }, w, connect_ms: 0 }
    }
}

impl WsReader {
    /// Non-blocking liveness probe of an idle socket: pending read = healthy; EOF, error or
    /// unexpected data (ping/close frame; the bytes are consumed, so the socket must be dropped) = dead.
    fn is_alive(&mut self) -> bool {
        let mut cx = Context::from_waker(std::task::Waker::noop());
        let mut b = [0u8; 1];
        let mut rb = tokio::io::ReadBuf::new(&mut b);
        matches!(Pin::new(&mut self.r).poll_read(&mut cx, &mut rb), Poll::Pending)
    }

    /// Reads one frame and appends its (unmasked) payload to `out`. Returns (opcode, fin).
    async fn read_frame_into(&mut self, out: &mut Vec<u8>) -> std::io::Result<(u8, bool)> {
        let mut h = [0u8; 2];
        self.r.read_exact(&mut h).await?;
        let fin = h[0] & 0x80 != 0;
        let op = h[0] & 0x0f;
        let masked = h[1] & 0x80 != 0;
        let mut len = (h[1] & 0x7f) as u64;
        if len == 126 {
            let mut b = [0u8; 2];
            self.r.read_exact(&mut b).await?;
            len = u16::from_be_bytes(b) as u64;
        } else if len == 127 {
            let mut b = [0u8; 8];
            self.r.read_exact(&mut b).await?;
            len = u64::from_be_bytes(b);
        }
        if len > MAX_MESSAGE {
            return Err(std::io::Error::new(std::io::ErrorKind::InvalidData, "frame too large"));
        }
        let mut mask = [0u8; 4];
        if masked {
            self.r.read_exact(&mut mask).await?;
        }
        if op >= 0x8 && len > 125 {
            return Err(std::io::Error::new(std::io::ErrorKind::InvalidData, "control frame too large"));
        }
        let start = out.len();
        if len <= 64 * 1024 {
            out.resize(start + len as usize, 0);
            self.r.read_exact(&mut out[start..]).await?;
        } else {
            // big frame: grow as data really arrives instead of trusting the length header
            let got = (&mut self.r).take(len).read_to_end(out).await?;
            if got as u64 != len {
                return Err(std::io::ErrorKind::UnexpectedEof.into());
            }
        }
        if masked {
            mask_in_place(&mut out[start..], mask);
        }
        Ok((op, fin))
    }

    /// Next complete binary message; Ok(None) once the peer closed the connection.
    pub async fn recv(&mut self) -> std::io::Result<Option<Vec<u8>>> {
        let mut v = Vec::new();
        Ok(if self.recv_into(&mut v).await? { Some(v) } else { None })
    }

    /// Like `recv`, but reuses `out` (cleared first). Ok(false) = the peer closed the connection.
    pub async fn recv_into(&mut self, out: &mut Vec<u8>) -> std::io::Result<bool> {
        out.clear();
        let mut in_frag = false;
        loop {
            let start = out.len();
            let (op, fin) = self.read_frame_into(out).await?;
            match op {
                0x8 => {
                    let n = (out.len() - start).min(2);
                    let echo = out[start..start + n].to_vec();
                    let _ = self.w.control(0x8, &echo).await;
                    out.clear();
                    return Ok(false);
                }
                0x9 => {
                    let pong = out[start..].to_vec();
                    let _ = self.w.control(0xA, &pong).await;
                    out.truncate(start);
                }
                0xA => out.truncate(start),
                0x0 => {
                    if in_frag {
                        if out.len() as u64 > MAX_MESSAGE {
                            return Err(std::io::Error::new(std::io::ErrorKind::InvalidData, "message too large"));
                        }
                        if fin {
                            return Ok(true);
                        }
                    } else {
                        out.truncate(start);
                    }
                }
                0x1 | 0x2 => {
                    if in_frag {
                        // a new message while one is unfinished: the old fragments are dropped
                        out.drain(..start);
                    }
                    if fin {
                        return Ok(true);
                    }
                    in_frag = true;
                }
                _ => out.truncate(start),
            }
        }
    }
}

#[cfg(test)]
mod frag_tests {
    use super::*;
    use tokio::io::AsyncReadExt;
    use tokio::net::TcpListener;

    #[tokio::test]
    async fn clienthello_is_split_but_intact() {
        set_tls_fragment(true);
        let l = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = l.local_addr().unwrap();
        let srv = tokio::spawn(async move {
            let (mut s, _) = l.accept().await.unwrap();
            let mut got = vec![0u8; 200];
            s.read_exact(&mut got).await.unwrap();
            got
        });
        let mut f = FragTcp::new(TcpStream::connect(addr).await.unwrap());
        let mut data = vec![0x16, 0x03, 0x01];
        data.extend((0..197u16).map(|i| i as u8));
        // each write() reports how much the wrapper accepted: 1, 5, 24, then the rest
        let mut sizes = vec![];
        let mut off = 0;
        while off < data.len() {
            let n = f.write(&data[off..]).await.unwrap();
            sizes.push(n);
            off += n;
        }
        f.flush().await.unwrap();
        assert_eq!(sizes, vec![1, 5, 24, 170], "unexpected split: {sizes:?}");
        assert_eq!(srv.await.unwrap(), data, "bytes must arrive unchanged");
    }

    #[tokio::test]
    async fn non_tls_first_write_is_not_fragmented() {
        set_tls_fragment(true);
        let l = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = l.local_addr().unwrap();
        let srv = tokio::spawn(async move {
            let (mut s, _) = l.accept().await.unwrap();
            let mut buf = [0u8; 64];
            s.read(&mut buf).await.unwrap()
        });
        let mut f = FragTcp::new(TcpStream::connect(addr).await.unwrap());
        f.write_all(b"GET / HTTP/1.1\r\n\r\n").await.unwrap();
        assert_eq!(srv.await.unwrap(), 18);
    }
}

#[cfg(test)]
mod http_tests {
    use super::*;

    fn resp(head_extra: &str, body: &[u8]) -> Vec<u8> {
        let mut v = format!("HTTP/1.1 200 OK\r\n{head_extra}\r\n").into_bytes();
        v.extend_from_slice(body);
        v
    }

    #[test]
    fn plain_and_status() {
        assert_eq!(parse_http_response(&resp("", b"hello"), 100).unwrap(), "hello");
        assert!(parse_http_response(b"HTTP/1.1 404 NF\r\n\r\nx", 100).is_err());
        assert!(parse_http_response(&resp("", &[b'a'; 11]), 10).is_err());
    }

    #[test]
    fn chunked_with_extensions_and_multibyte() {
        let body = "5;ext=1\r\nhello\r\n3\r\n\u{e9}!\r\n0\r\n\r\n";
        let r = resp("Transfer-Encoding: chunked\r\n", body.as_bytes());
        assert_eq!(parse_http_response(&r, 100).unwrap(), "hello\u{e9}!");
        // a chunk boundary inside a multi-byte char must not panic
        let mut b = b"2\r\n".to_vec();
        b.extend_from_slice(&"\u{e9}".as_bytes()[..1]);
        b.push(b'x');
        b.extend_from_slice(b"\r\n0\r\n\r\n");
        assert!(dechunk(&b, 100).is_ok());
    }

    #[test]
    fn chunked_errors_and_cap() {
        assert!(dechunk(b"zz\r\nabc\r\n", 100).is_err());
        assert!(dechunk(b"5\r\nab", 100).is_err());
        assert!(dechunk(b"4\r\nabcd\r\n4\r\nabcd\r\n0\r\n\r\n", 6).is_err());
        assert!(dechunk(b"ffffffffffffffff\r\n", 100).is_err());
    }
}

#[cfg(test)]
mod alive_tests {
    use super::*;
    use tokio::net::TcpListener;

    #[tokio::test]
    async fn idle_socket_liveness() {
        let l = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = l.local_addr().unwrap();
        let c = TcpStream::connect(addr).await.unwrap();
        let (srv, _) = l.accept().await.unwrap();
        let stream: Stream = Box::new(c);
        let (r, w) = tokio::io::split(stream);
        let w = WsWriter::new(w);
        let mut conn = WsConn { r: WsReader { r, w: w.clone() }, w, connect_ms: 0 };
        assert!(conn.is_alive());
        drop(srv);
        tokio::time::sleep(Duration::from_millis(100)).await;
        assert!(!conn.is_alive());
    }
}
