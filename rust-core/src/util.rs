//! Pure helpers (std only): domain decoding/censoring, DC list parsing, frame masking, MsgSplitter.
use std::collections::BTreeMap;
use std::net::Ipv4Addr;

pub const HANDSHAKE_LEN: usize = 64;
pub const PROTO_ABRIDGED: u32 = 0xEFEF_EFEF;
pub const PROTO_INTERMEDIATE: u32 = 0xEEEE_EEEE;
pub const PROTO_PADDED: u32 = 0xDDDD_DDDD;

pub fn dc_default_ip(dc: u32, test: bool) -> Option<&'static str> {
    if test {
        return match dc {
            1 => Some("149.154.175.10"),
            2 => Some("149.154.167.40"),
            3 => Some("149.154.175.117"),
            _ => None,
        };
    }
    match dc {
        1 => Some("149.154.175.50"),
        2 => Some("149.154.167.51"),
        3 => Some("149.154.175.100"),
        4 => Some("149.154.167.91"),
        5 => Some("149.154.171.5"),
        203 => Some("91.105.192.100"),
        _ => None,
    }
}

/// DC numbers a client may ask for (real DCs are 1..=5 and 203; leave generous headroom).
pub fn valid_dc(dc: u32) -> bool {
    (1..=1000).contains(&dc)
}

/// Signed DC index for the relay init (negative = media); None for an out-of-range DC.
pub fn dc_index(dc: u32, media: bool) -> Option<i16> {
    if !valid_dc(dc) {
        return None;
    }
    let v = i16::try_from(dc).ok()?;
    Some(if media { -v } else { v })
}

/// Enables SO_KEEPALIVE on a connected socket (the idle/interval timers stay at OS defaults:
/// tokio exposes no setter for them and no new dependency is allowed). Best effort.
pub fn enable_keepalive(s: &tokio::net::TcpStream) {
    // Duplicate the descriptor: socket options live on the shared socket, so setting it through
    // a short-lived TcpSocket built from the duplicate affects the original stream too.
    #[cfg(unix)]
    let dup = {
        use std::os::fd::AsFd;
        s.as_fd().try_clone_to_owned().map(std::net::TcpStream::from)
    };
    #[cfg(windows)]
    let dup = {
        use std::os::windows::io::AsSocket;
        s.as_socket().try_clone_to_owned().map(std::net::TcpStream::from)
    };
    if let Ok(d) = dup {
        let _ = tokio::net::TcpSocket::from_std_stream(d).set_keepalive(true);
    }
}

/// Telegram DCs accept MTProto on all of these; a block on one port is often not on the others.
pub const TG_TCP_PORTS: [u16; 3] = [443, 80, 5222];

pub fn ws_domains(dc: u32, media: bool) -> Vec<String> {
    let dc = if dc == 203 { 2 } else { dc };
    if media {
        vec![format!("kws{dc}-1.web.telegram.org"), format!("kws{dc}.web.telegram.org")]
    } else {
        vec![format!("kws{dc}.web.telegram.org")]
    }
}

const CF_ENC: [&str; 20] = [
    "virkgj.com", "vmmzovy.com", "mkuosckvso.com", "zaewayzmplad.com", "twdmbzcm.com",
    "awzwsldi.com", "clngqrflngqin.com", "tjacxbqtj.com", "bxaxtxmrw.com", "dmohrsgmohcrwb.com",
    "vwbmtmoi.com", "khgrre.com", "ulihssf.com", "tmhqsdqmfpmk.com", "xwuwoqbm.com",
    "orgcnunpj.com", "zhkuldz.com", "zypoljnslxa.com", "efabnxaowuzs.com", "zaftuzsftqdq.com",
];

/// Decodes the obfuscated default Cloudflare domains (same scheme as the Python core).
pub fn decode_domain(s: &str) -> String {
    if !s.ends_with(".com") {
        return s.to_string();
    }
    let p = &s[..s.len() - 4];
    let n = p.chars().filter(|c| c.is_ascii_alphabetic()).count() as i32;
    let mut out: String = p
        .chars()
        .map(|c| {
            if c.is_ascii_alphabetic() {
                let base = if c.is_ascii_lowercase() { 97 } else { 65 };
                let v = ((c as i32 - base - n) % 26 + 26) % 26 + base;
                v as u8 as char
            } else {
                c
            }
        })
        .collect();
    out.push_str(".co.uk");
    out
}

pub fn default_cf_domains() -> Vec<String> {
    CF_ENC.iter().map(|d| decode_domain(d)).collect()
}

pub fn valid_domain(d: &str) -> bool {
    if d.is_empty() || d.len() > 253 || d.starts_with('.') || d.ends_with('.') || !d.contains('.') {
        return false;
    }
    d.split('.').all(|l| {
        !l.is_empty()
            && l.len() <= 63
            && !l.starts_with('-')
            && !l.ends_with('-')
            && l.chars().all(|c| c.is_ascii_alphanumeric() || c == '-')
    })
}

/// Splits on commas/newlines/spaces, lowercases, drops invalid and duplicates.
pub fn coerce_domains<S: AsRef<str>>(items: &[S]) -> Vec<String> {
    let mut out: Vec<String> = Vec::new();
    for it in items {
        for part in it.as_ref().split(|c: char| c == ',' || c == '\n' || c.is_whitespace()) {
            let d = part.trim().to_lowercase();
            if valid_domain(&d) && !out.contains(&d) {
                out.push(d);
            }
        }
    }
    out
}

/// "2:149.154.167.220" lines -> map. Err(text) on a bad entry.
pub fn parse_dc_ip<S: AsRef<str>>(items: &[S]) -> Result<BTreeMap<u32, String>, String> {
    let mut m = BTreeMap::new();
    for it in items {
        let t = it.as_ref().trim();
        if t.is_empty() {
            continue;
        }
        let (dc, ip) = t.split_once(':').ok_or_else(|| format!("bad dc_ip entry: {t}"))?;
        let dc: u32 = dc.trim().parse().map_err(|_| format!("bad DC number: {t}"))?;
        let ip = ip.trim();
        ip.parse::<Ipv4Addr>().map_err(|_| format!("bad IP: {t}"))?;
        m.insert(dc, ip.to_string());
    }
    Ok(m)
}

/// Masks hex runs of >= 32 chars (secrets) and half-hides domain names, like the Python log filters.
pub fn sanitize_log(line: &str) -> String {
    let mut out = String::with_capacity(line.len());
    let chars: Vec<char> = line.chars().collect();
    let is_tok = |c: char| c.is_ascii_alphanumeric() || c == '.' || c == '-' || c == '_';
    let mut i = 0;
    while i < chars.len() {
        if is_tok(chars[i]) {
            let mut j = i;
            while j < chars.len() && is_tok(chars[j]) {
                j += 1;
            }
            let tok: String = chars[i..j].iter().collect();
            out.push_str(&sanitize_token(&tok));
            i = j;
        } else {
            out.push(chars[i]);
            i += 1;
        }
    }
    out
}

fn sanitize_token(tok: &str) -> String {
    // secret-like: 32+ hex chars anywhere in the token
    let hex_run = {
        let mut best = 0;
        let mut cur = 0;
        for c in tok.chars() {
            if c.is_ascii_hexdigit() {
                cur += 1;
                best = best.max(cur);
            } else {
                cur = 0;
            }
        }
        best
    };
    if hex_run >= 32 {
        return "<secret>".to_string();
    }
    let t = tok.trim_end_matches('.');
    let trail = &tok[t.len()..];
    let labels: Vec<&str> = t.split('.').collect();
    if labels.len() < 2 {
        return tok.to_string();
    }
    let last = labels[labels.len() - 1];
    if last.len() < 2 || !last.chars().all(|c| c.is_ascii_alphabetic()) {
        return tok.to_string(); // IPs, versions, "1.5s"
    }
    if labels.iter().any(|l| l.is_empty()) {
        return tok.to_string();
    }
    let norm = t.to_lowercase();
    if norm == "telegram.org" || norm.ends_with(".telegram.org") || norm.ends_with(".log") {
        return tok.to_string();
    }
    let mut parts: Vec<String> = Vec::new();
    for (i, l) in labels.iter().enumerate() {
        if i == labels.len() - 1 {
            parts.push((*l).to_string());
        } else {
            let keep = l.chars().count() / 2;
            let head: String = l.chars().take(keep).collect();
            parts.push(format!("{}{}", head, "*".repeat(l.chars().count() - keep)));
        }
    }
    format!("{}{}", parts.join("."), trail)
}

// ---- WebSocket frames ----------------------------------------------------------------------

pub fn mask_in_place(data: &mut [u8], mask: [u8; 4]) {
    // 8 bytes at a time; native-endian load/store keeps the byte order of the mask intact
    let m8 = u64::from_ne_bytes([mask[0], mask[1], mask[2], mask[3], mask[0], mask[1], mask[2], mask[3]]);
    let mut it = data.chunks_exact_mut(8);
    for c in &mut it {
        let v = u64::from_ne_bytes([c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7]]) ^ m8;
        c.copy_from_slice(&v.to_ne_bytes());
    }
    // the tail starts at a multiple of 8, so the mask phase restarts at 0
    for (i, b) in it.into_remainder().iter_mut().enumerate() {
        *b ^= mask[i & 3];
    }
}

/// Appends a client (masked) frame to `out`: header, mask, then the payload masked as it is copied.
pub fn build_frame_into(out: &mut Vec<u8>, op: u8, data: &[u8], mask: [u8; 4]) {
    let n = data.len();
    out.reserve(n + 14);
    out.push(0x80 | op);
    if n < 126 {
        out.push(0x80 | n as u8);
    } else if n < 65536 {
        out.push(0x80 | 126);
        out.extend_from_slice(&(n as u16).to_be_bytes());
    } else {
        out.push(0x80 | 127);
        out.extend_from_slice(&(n as u64).to_be_bytes());
    }
    out.extend_from_slice(&mask);
    let start = out.len();
    out.extend_from_slice(data);
    mask_in_place(&mut out[start..], mask);
}

/// A client (masked) frame.
pub fn build_frame(op: u8, data: &[u8], mask: [u8; 4]) -> Vec<u8> {
    let mut f = Vec::with_capacity(data.len() + 14);
    build_frame_into(&mut f, op, data, mask);
    f
}

// ---- MTProto transport packet splitter -----------------------------------------------------

/// Splits a TCP stream into MTProto transport packets so each goes out as its own WS frame.
pub struct MsgSplitter {
    proto: u32,
    cipher: Vec<u8>,
    plain: Vec<u8>,
    disabled: bool,
}

impl MsgSplitter {
    pub fn new(proto: u32) -> Self {
        Self { proto, cipher: Vec::new(), plain: Vec::new(), disabled: false }
    }

    pub fn split(&mut self, chunk: &[u8], plain: &[u8]) -> Vec<Vec<u8>> {
        let mut parts = Vec::new();
        self.split_with(chunk, plain, |p| parts.push(p.to_vec()));
        parts
    }

    /// Like `split`, but appends each packet to `out` as a masked binary WebSocket frame
    /// (one random mask per frame). Returns the number of frames. No per-packet allocation.
    pub fn split_frames(&mut self, chunk: &[u8], plain: &[u8], out: &mut Vec<u8>) -> usize {
        let mut n = 0;
        self.split_with(chunk, plain, |p| {
            build_frame_into(out, 0x2, p, rand::random());
            n += 1;
        });
        n
    }

    fn split_with(&mut self, chunk: &[u8], plain: &[u8], mut emit: impl FnMut(&[u8])) {
        if chunk.is_empty() {
            return;
        }
        if self.disabled {
            emit(chunk);
            return;
        }
        // Nothing buffered (the common case): parse the caller's slices directly and only copy
        // the incomplete tail. Otherwise append to the carry-over buffers first.
        let direct = self.cipher.is_empty();
        if !direct {
            self.cipher.extend_from_slice(chunk);
            self.plain.extend_from_slice(plain);
        }
        let (c, p): (&[u8], &[u8]) = if direct { (chunk, plain) } else { (&self.cipher, &self.plain) };
        let mut offset = 0usize;
        let buf_len = c.len();
        let mut give_up = false;
        while offset < buf_len {
            match Self::next_len(self.proto, p, offset, buf_len - offset) {
                None => break,
                Some(0) => {
                    emit(&c[offset..]);
                    offset = buf_len;
                    give_up = true;
                    break;
                }
                Some(n) => {
                    emit(&c[offset..offset + n]);
                    offset += n;
                }
            }
        }
        if give_up {
            self.disabled = true;
        }
        if direct {
            if offset < buf_len {
                self.cipher.extend_from_slice(&chunk[offset..]);
                self.plain.extend_from_slice(&plain[offset..]);
            }
        } else if offset > 0 {
            self.cipher.drain(..offset);
            self.plain.drain(..offset);
        }
    }

    pub fn flush(&mut self) -> Vec<Vec<u8>> {
        if self.cipher.is_empty() {
            return vec![];
        }
        let tail = std::mem::take(&mut self.cipher);
        self.plain.clear();
        vec![tail]
    }

    /// Some(n>0) = a full packet of n bytes; None = need more data; Some(0) = give up splitting.
    fn next_len(proto: u32, plain: &[u8], offset: usize, avail: usize) -> Option<usize> {
        if avail == 0 {
            return None;
        }
        match proto {
            PROTO_ABRIDGED => {
                let first = plain[offset];
                let (payload, header) = if first == 0x7F || first == 0xFF {
                    if avail < 4 {
                        return None;
                    }
                    let p = &plain[offset + 1..offset + 4];
                    ((p[0] as usize | (p[1] as usize) << 8 | (p[2] as usize) << 16) * 4, 4)
                } else {
                    (((first & 0x7F) as usize) * 4, 1)
                };
                if payload == 0 {
                    return Some(0);
                }
                let total = header + payload;
                if avail < total { None } else { Some(total) }
            }
            PROTO_INTERMEDIATE | PROTO_PADDED => {
                if avail < 4 {
                    return None;
                }
                let p = &plain[offset..offset + 4];
                let payload = (u32::from_le_bytes([p[0], p[1], p[2], p[3]]) & 0x7FFF_FFFF) as usize;
                if payload == 0 {
                    return Some(0);
                }
                let total = 4 + payload;
                if avail < total { None } else { Some(total) }
            }
            _ => Some(0),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn dc_range() {
        assert!(!valid_dc(0));
        assert!(valid_dc(1) && valid_dc(5) && valid_dc(203) && valid_dc(1000));
        assert!(!valid_dc(1001));
        assert!(!valid_dc(32768));
        assert!(!valid_dc(u32::MAX));
    }

    #[test]
    fn dc_index_checks() {
        assert_eq!(dc_index(2, false), Some(2));
        assert_eq!(dc_index(2, true), Some(-2));
        assert_eq!(dc_index(32768, true), None);
        assert_eq!(dc_index(0, false), None);
    }

    #[test]
    fn splitter_intermediate_and_abridged() {
        // intermediate: two packets (len 8 + 4 byte header, len 4 + header) in one chunk, plus a partial
        let mut data = Vec::new();
        data.extend_from_slice(&8u32.to_le_bytes());
        data.extend_from_slice(&[1u8; 8]);
        data.extend_from_slice(&4u32.to_le_bytes());
        data.extend_from_slice(&[2u8; 4]);
        data.extend_from_slice(&8u32.to_le_bytes()); // partial third
        let mut sp = MsgSplitter::new(PROTO_INTERMEDIATE);
        let parts = sp.split(&data, &data);
        assert_eq!(parts.len(), 2);
        assert_eq!(parts[0].len(), 12);
        assert_eq!(parts[1].len(), 8);
        assert_eq!(sp.flush().len(), 1);

        // abridged: 2 words = 8 bytes payload + 1 header, split across chunks
        let mut sp = MsgSplitter::new(PROTO_ABRIDGED);
        let mut pkt = vec![2u8];
        pkt.extend_from_slice(&[7u8; 8]);
        assert!(sp.split(&pkt[..5], &pkt[..5]).is_empty());
        let parts = sp.split(&pkt[5..], &pkt[5..]);
        assert_eq!(parts, vec![pkt.clone()]);
    }

    #[test]
    fn mask_matches_naive_for_all_tails() {
        let mask = [0x12, 0x34, 0x56, 0x78];
        for n in 0..70usize {
            let src: Vec<u8> = (0..n).map(|i| (i * 13 + 5) as u8).collect();
            let mut fast = src.clone();
            mask_in_place(&mut fast, mask);
            let naive: Vec<u8> = src.iter().enumerate().map(|(i, b)| b ^ mask[i & 3]).collect();
            assert_eq!(fast, naive, "len {n}");
        }
        let mut f = Vec::new();
        build_frame_into(&mut f, 0x2, &[1, 2, 3], mask);
        assert_eq!(f, build_frame(0x2, &[1, 2, 3], mask));
        assert_eq!(&f[..2], &[0x82, 0x83]);
    }
}
