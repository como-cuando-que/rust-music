use reqwest::RequestBuilder;
use sha1::{Digest, Sha1};
use std::time::{SystemTime, UNIX_EPOCH};

#[derive(Debug, Clone)]
pub struct AuthSession {
    pub cookie: String,
    pub data_sync_id: Option<String>,
    pub visitor_data: Option<String>,
    pub account_name: Option<String>,
    pub account_handle: Option<String>,
    pub account_avatar: Option<String>,
}

pub fn extract_cookie_value(cookie: &str, name: &str) -> Option<String> {
    for part in cookie.split(';') {
        let trimmed = part.trim();
        if let Some((k, v)) = trimmed.split_once('=') {
            if k.trim() == name {
                let val = v.trim();
                if !val.is_empty() {
                    return Some(val.to_string());
                }
            }
        }
    }
    None
}

pub fn extract_sapisid(cookie: &str) -> Option<String> {
    extract_cookie_value(cookie, "SAPISID")
        .or_else(|| extract_cookie_value(cookie, "__Secure-3PAPISID"))
}

pub fn build_sapisidhash(sapisid: &str, origin: &str) -> String {
    let ts = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);
    build_sapisidhash_at(sapisid, origin, ts)
}

fn sha1_hex(payload: &str) -> String {
    let mut hasher = Sha1::new();
    hasher.update(payload.as_bytes());
    let digest = hasher.finalize();
    let mut hex = String::with_capacity(digest.len() * 2);
    for byte in digest {
        use std::fmt::Write;
        let _ = write!(&mut hex, "{byte:02x}");
    }
    hex
}

pub fn build_sapisidhash_at(sapisid: &str, origin: &str, ts_sec: u64) -> String {
    let hex = sha1_hex(&format!("{ts_sec} {sapisid} {origin}"));
    format!("SAPISIDHASH {ts_sec}_{hex}")
}

pub fn build_authorization_header(cookie: &str, origin: &str, ts_sec: u64) -> Option<String> {
    let mut parts = Vec::with_capacity(3);
    if let Some(sapisid) = extract_sapisid(cookie) {
        parts.push(format!(
            "SAPISIDHASH {ts_sec}_{}",
            sha1_hex(&format!("{ts_sec} {sapisid} {origin}"))
        ));
    }
    if let Some(sap1p) = extract_cookie_value(cookie, "__Secure-1PAPISID") {
        parts.push(format!(
            "SAPISID1PHASH {ts_sec}_{}",
            sha1_hex(&format!("{ts_sec} {sap1p} {origin}"))
        ));
    }
    if let Some(sap3p) = extract_cookie_value(cookie, "__Secure-3PAPISID") {
        parts.push(format!(
            "SAPISID3PHASH {ts_sec}_{}",
            sha1_hex(&format!("{ts_sec} {sap3p} {origin}"))
        ));
    }
    if parts.is_empty() {
        None
    } else {
        Some(parts.join(" "))
    }
}

/// For Google Brand Accounts, `data_sync_id` is `"brandPageId||ownerUserId"`.
/// For personal accounts, it is `"ownerUserId||"` (empty second part) and must NOT
/// send `X-Goog-PageId`.
pub fn brand_page_id(data_sync_id: Option<&str>) -> Option<String> {
    let raw = data_sync_id?.trim();
    if raw.is_empty() {
        return None;
    }
    let (first, second) = raw.split_once("||")?;
    let f = first.trim();
    let s = second.trim();
    if !f.is_empty() && !s.is_empty() {
        Some(f.to_string())
    } else {
        None
    }
}

pub fn apply_web_remix_auth(mut req: RequestBuilder, auth: &AuthSession) -> RequestBuilder {
    const ORIGIN: &str = "https://music.youtube.com";
    req = req
        .header("Cookie", &auth.cookie)
        .header("X-Origin", ORIGIN)
        .header("X-Goog-AuthUser", "0");
    let ts = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);
    if let Some(auth_header) = build_authorization_header(&auth.cookie, ORIGIN, ts) {
        req = req.header("Authorization", auth_header);
    }
    if let Some(page_id) = brand_page_id(auth.data_sync_id.as_deref()) {
        req = req.header("X-Goog-PageId", page_id);
    }
    req
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_extract_sapisid() {
        assert_eq!(
            extract_sapisid("HSID=abc; SAPISID=my_sap_123; SID=xyz").as_deref(),
            Some("my_sap_123")
        );
        assert_eq!(
            extract_sapisid("__Secure-3PAPISID=sec_3p; SID=xyz").as_deref(),
            Some("sec_3p")
        );
        assert_eq!(extract_sapisid("SID=xyz; HSID=abc"), None);
    }

    #[test]
    fn test_build_sapisidhash_format() {
        let h = build_sapisidhash_at("secret", "https://music.youtube.com", 1_700_000_000);
        assert!(h.starts_with("SAPISIDHASH 1700000000_"));
        let hex_part = h.split('_').nth(1).unwrap();
        assert_eq!(hex_part.len(), 40);
        assert!(hex_part.chars().all(|c| c.is_ascii_hexdigit()));
    }

    #[test]
    fn test_brand_page_id() {
        assert_eq!(brand_page_id(Some("1234567890||")), None);
        assert_eq!(brand_page_id(Some("1234567890")), None);
        assert_eq!(brand_page_id(Some("")), None);
        assert_eq!(brand_page_id(None), None);
        assert_eq!(
            brand_page_id(Some("brandPage123||owner456")).as_deref(),
            Some("brandPage123")
        );
    }

    #[test]
    fn test_build_authorization_header_multi_scheme() {
        let cookie = "SAPISID=s0; __Secure-1PAPISID=s1; __Secure-3PAPISID=s3";
        let hdr = build_authorization_header(cookie, "https://music.youtube.com", 1_700_000_000).unwrap();
        let parts: Vec<&str> = hdr.split(' ').collect();
        assert_eq!(parts.len(), 6);
        assert_eq!(parts[0], "SAPISIDHASH");
        assert_eq!(parts[2], "SAPISID1PHASH");
        assert_eq!(parts[4], "SAPISID3PHASH");
    }
}
