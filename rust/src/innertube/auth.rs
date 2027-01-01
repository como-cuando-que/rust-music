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

pub fn extract_sapisid(cookie: &str) -> Option<String> {
    let mut fallback: Option<String> = None;
    for part in cookie.split(';') {
        let trimmed = part.trim();
        if let Some((k, v)) = trimmed.split_once('=') {
            let key = k.trim();
            let val = v.trim();
            if val.is_empty() {
                continue;
            }
            if key == "SAPISID" {
                return Some(val.to_string());
            }
            if key == "__Secure-3PAPISID" {
                fallback = Some(val.to_string());
            }
        }
    }
    fallback
}

pub fn build_sapisidhash(sapisid: &str, origin: &str) -> String {
    let ts = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);
    build_sapisidhash_at(sapisid, origin, ts)
}

pub fn build_sapisidhash_at(sapisid: &str, origin: &str, ts_sec: u64) -> String {
    let mut hasher = Sha1::new();
    let payload = format!("{ts_sec} {sapisid} {origin}");
    hasher.update(payload.as_bytes());
    let digest = hasher.finalize();
    let mut hex = String::with_capacity(digest.len() * 2);
    for byte in digest {
        use std::fmt::Write;
        let _ = write!(&mut hex, "{byte:02x}");
    }
    format!("SAPISIDHASH {ts_sec}_{hex}")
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
    if let Some(sapisid) = extract_sapisid(&auth.cookie) {
        req = req.header("Authorization", build_sapisidhash(&sapisid, ORIGIN));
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
}
