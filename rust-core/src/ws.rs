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

use crate::util::{build_frame, mask_in_place};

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

const MAX_MESSAGE: u64 = 16 * 1024 * 1024;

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

fn provider() -> Arc<CryptoProvider> {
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
        tls.read_to_end(&mut raw).await.map_err(WsError::io)?;
        let text = String::from_utf8_lossy(&raw).to_string();
        let (head, body) = text.split_once("\r\n\r\n").ok_or_else(|| WsError("bad response".into()))?;
        if !head.starts_with("HTTP/1.1 200") {
            return Err(WsError(format!("HTTP {}", head.lines().next().unwrap_or(""))));
        }
        // chunked transfer: de-chunk simply
        if head.to_ascii_lowercase().contains("transfer-encoding: chunked") {
            let mut out = String::new();
            let mut rest = body;
            while let Some((len_line, after)) = rest.split_once("\r\n") {
                let n = usize::from_str_radix(len_line.trim(), 16).unwrap_or(0);
                if n == 0 || after.len() < n {
                    break;
                }
                out.push_str(&after[..n]);
                rest = after[n..].trim_start_matches("\r\n");
            }
            return Ok(out);
        }
        Ok(body.to_string())
    };
    timeout(tmo, run).await.unwrap_or(Err(WsError::timeout()))
}

// ---- connection -------------------------------------------------------------------------------

#[derive(Clone)]
pub struct WsWriter {
    inner: Arc<Mutex<WriteHalf<Stream>>>,
}

pub struct WsReader {
    r: ReadHalf<Stream>,
    w: WsWriter,
}

pub struct WsConn {
    pub r: WsReader,
    pub w: WsWriter,
}

/// Opens TCP to `host` (name or IP), optionally TLS (`sni` set = fronting, no cert check),
/// and performs the WebSocket upgrade for `path` with `Host: domain`.
pub async fn connect(
    host: &str, domain: &str, tmo: Duration, path: &str, sni: Option<&str>, secure: bool,
) -> Result<WsConn, WsError> {
    let setup = async {
        let port = if secure { 443 } else { 80 };
        let tcp = TcpStream::connect((host, port)).await.map_err(WsError::io)?;
        let _ = tcp.set_nodelay(true);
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
    let w = WsWriter { inner: Arc::new(Mutex::new(w)) };
    Ok(WsConn { r: WsReader { r, w: w.clone() }, w })
}

impl WsWriter {
    pub async fn send(&self, data: &[u8]) -> std::io::Result<()> {
        let f = build_frame(0x2, data, rand::random());
        let mut g = self.inner.lock().await;
        g.write_all(&f).await?;
        g.flush().await
    }

    pub async fn send_batch(&self, parts: &[Vec<u8>]) -> std::io::Result<()> {
        let mut buf = Vec::new();
        for p in parts {
            buf.extend_from_slice(&build_frame(0x2, p, rand::random()));
        }
        let mut g = self.inner.lock().await;
        g.write_all(&buf).await?;
        g.flush().await
    }

    async fn control(&self, op: u8, payload: &[u8]) -> std::io::Result<()> {
        let f = build_frame(op, payload, rand::random());
        let mut g = self.inner.lock().await;
        g.write_all(&f).await?;
        g.flush().await
    }

    pub async fn close(&self) {
        let _ = timeout(Duration::from_secs(2), async {
            let _ = self.control(0x8, &[]).await;
            let mut g = self.inner.lock().await;
            let _ = g.shutdown().await;
        })
        .await;
    }
}

impl WsReader {
    async fn read_frame(&mut self) -> std::io::Result<(u8, Vec<u8>, bool)> {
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
        let mut payload = vec![0u8; len as usize];
        self.r.read_exact(&mut payload).await?;
        if masked {
            mask_in_place(&mut payload, mask);
        }
        Ok((op, payload, fin))
    }

    /// Next complete binary message; Ok(None) once the peer closed the connection.
    pub async fn recv(&mut self) -> std::io::Result<Option<Vec<u8>>> {
        let mut frag: Vec<u8> = Vec::new();
        let mut in_frag = false;
        loop {
            let (op, payload, fin) = self.read_frame().await?;
            match op {
                0x8 => {
                    let n = payload.len().min(2);
                    let _ = self.w.control(0x8, &payload[..n]).await;
                    return Ok(None);
                }
                0x9 => {
                    let _ = self.w.control(0xA, &payload).await;
                }
                0xA => {}
                0x0 => {
                    if in_frag {
                        frag.extend_from_slice(&payload);
                        if frag.len() as u64 > MAX_MESSAGE {
                            return Err(std::io::Error::new(std::io::ErrorKind::InvalidData, "message too large"));
                        }
                        if fin {
                            return Ok(Some(frag));
                        }
                    }
                }
                0x1 | 0x2 => {
                    if fin {
                        return Ok(Some(payload));
                    }
                    frag = payload;
                    in_frag = true;
                }
                _ => {}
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
