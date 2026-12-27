use std::collections::BTreeMap;

use crate::util::{coerce_domains, parse_dc_ip, valid_domain};

pub struct Cfg {
    pub host: String,
    pub port: u16,
    pub secret: [u8; 16],
    pub dc: BTreeMap<u32, String>,
    pub cfproxy: bool,
    pub user_domains: Vec<String>,
    pub workers: Vec<String>,
    pub pool_size: usize,
    pub no_secure: bool,
    /// "auto" (TLS:443 then plain:80), "plain", "tls"
    pub cf_mode: String,
    pub force_test_dc: bool,
    /// Fake-TLS masking domain; empty = Fake-TLS off.
    pub fake_tls_domain: String,
    pub h2_media: bool,
    /// Accept a PROXY protocol v1 header (behind nginx/haproxy).
    pub proxy_protocol: bool,
    /// Split the TLS ClientHello into small TCP segments (anti-DPI).
    pub tls_fragment: bool,
}

fn str_list(v: Option<&serde_json::Value>) -> Vec<String> {
    match v {
        Some(serde_json::Value::Array(a)) => a.iter().filter_map(|x| x.as_str().map(str::to_string)).collect(),
        Some(serde_json::Value::String(s)) => vec![s.clone()],
        _ => vec![],
    }
}

pub fn parse(json: &str) -> Result<Cfg, String> {
    let v: serde_json::Value = serde_json::from_str(json).map_err(|e| format!("Bad config: {e}"))?;
    let secret_hex = v["secret"].as_str().unwrap_or("");
    if secret_hex.len() != 32 {
        return Err("Secret must be exactly 32 hex characters".into());
    }
    if !secret_hex.bytes().all(|b| b.is_ascii_hexdigit()) {
        return Err("Secret must be valid hex".into());
    }
    let mut secret = [0u8; 16];
    for (i, b) in secret.iter_mut().enumerate() {
        // all ASCII hex digits, so the byte slicing is on char boundaries
        *b = u8::from_str_radix(&secret_hex[2 * i..2 * i + 2], 16).map_err(|_| "Secret must be valid hex".to_string())?;
    }
    let dc_list = match v.get("dc_ip") {
        Some(x) => str_list(Some(x)),
        None => vec!["4:149.154.167.220".into()],
    };
    let dc = parse_dc_ip(&dc_list)?;
    let port = match v.get("port") {
        None | Some(serde_json::Value::Null) => 1443,
        Some(p) => p.as_u64().ok_or_else(|| "Bad port".to_string())?,
    };
    if port == 0 || port > 65535 {
        return Err("Bad port".into());
    }
    let cf_mode = v["cf_mode"].as_str().unwrap_or("auto").trim().to_lowercase();
    if !matches!(cf_mode.as_str(), "auto" | "plain" | "tls") {
        return Err("cf_mode must be auto, plain or tls".into());
    }
    let fake_tls_domain = v["fake_tls_domain"].as_str().unwrap_or("").trim().to_lowercase();
    if !fake_tls_domain.is_empty() && !valid_domain(&fake_tls_domain) {
        return Err("Bad fake_tls_domain".into());
    }
    Ok(Cfg {
        host: v["host"].as_str().unwrap_or("127.0.0.1").to_string(),
        port: port as u16,
        secret,
        dc,
        cfproxy: v["cfproxy"].as_bool().unwrap_or(true),
        user_domains: coerce_domains(&str_list(v.get("cfproxy_user_domain"))),
        workers: coerce_domains(&str_list(v.get("cfproxy_worker_domain"))),
        pool_size: v["pool_size"].as_u64().unwrap_or(8).clamp(1, 64) as usize,
        no_secure: v["no_secure"].as_bool().unwrap_or(false),
        cf_mode,
        force_test_dc: v["force_test_dc"].as_bool().unwrap_or(false),
        fake_tls_domain,
        h2_media: v["h2_media"].as_bool().unwrap_or(true),
        proxy_protocol: v["proxy_protocol"].as_bool().unwrap_or(false),
        tls_fragment: v["tls_fragment"].as_bool().unwrap_or(false),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    const SEC: &str = "00112233445566778899aabbccddeeff";

    fn p(extra: &str) -> Result<Cfg, String> {
        parse(&format!("{{\"secret\":\"{SEC}\"{extra}}}"))
    }

    #[test]
    fn defaults_ok() {
        let c = p("").unwrap();
        assert_eq!((c.port, c.pool_size, c.cf_mode.as_str()), (1443, 8, "auto"));
        assert_eq!(c.dc.keys().copied().collect::<Vec<_>>(), vec![4]);
    }

    #[test]
    fn secret_validation() {
        // 32 bytes but non-ASCII (16 x 2-byte chars): must be an error, not a slice panic
        let j = format!("{{\"secret\":\"{}\"}}", "é".repeat(16));
        assert!(parse(&j).is_err());
        assert!(parse(&format!("{{\"secret\":\"+f{}\"}}", &SEC[2..])).is_err());
        assert!(parse("{\"secret\":\"abcd\"}").is_err());
    }

    #[test]
    fn domain_port_mode_pool() {
        assert!(p(",\"fake_tls_domain\":\"a.com\\r\\nb\"").is_err());
        assert!(p(",\"fake_tls_domain\":\"пример.рф\"").is_err());
        assert!(p(",\"fake_tls_domain\":\"nodots\"").is_err());
        assert_eq!(p(",\"fake_tls_domain\":\" Example.COM \"").unwrap().fake_tls_domain, "example.com");
        assert!(p(",\"port\":\"1443\"").is_err());
        assert!(p(",\"port\":0").is_err());
        assert!(p(",\"port\":70000").is_err());
        assert_eq!(p(",\"port\":8080").unwrap().port, 8080);
        assert!(p(",\"cf_mode\":\"bogus\"").is_err());
        assert_eq!(p(",\"cf_mode\":\"TLS\"").unwrap().cf_mode, "tls");
        assert_eq!(p(",\"pool_size\":0").unwrap().pool_size, 1);
        assert_eq!(p(",\"pool_size\":1000").unwrap().pool_size, 64);
    }
}
