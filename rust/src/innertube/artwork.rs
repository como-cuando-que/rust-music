use crate::innertube::lyrics::{clean_title, primary_artist_name};
use crate::innertube::InnerTubeClient;
use crate::models::AnimatedArtwork;
use crate::storage::Storage;
use serde_json::Value;
use std::time::Duration;

const SEARCH_TIMEOUT: Duration = Duration::from_secs(6);
const PAGE_TIMEOUT: Duration = Duration::from_secs(8);
const DESKTOP_UA: &str =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

fn normalize_key_part(s: &str) -> String {
    s.trim()
        .to_lowercase()
        .chars()
        .map(|c| if c.is_alphanumeric() { c } else { ' ' })
        .collect::<String>()
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

pub fn build_artwork_cache_key(title: &str, artist: &str, album_title: Option<&str>) -> String {
    let prim_artist = normalize_key_part(&primary_artist_name(artist));
    let target = album_title
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(normalize_key_part)
        .unwrap_or_else(|| normalize_key_part(&clean_title(title)));
    format!("{prim_artist}|{target}")
}

fn is_valid_m3u8(url: &str) -> bool {
    url.starts_with("https://") && url.contains(".m3u8") && !url.contains("iframe")
}

/// Extracts unique `https://mvod.itunes.apple.com/.../*.m3u8` URLs from Apple Music SSR HTML
/// and maps them to square (1:1) vs tall (3:4) variants based on surrounding marker keys.
pub fn parse_apple_music_motion_urls(html: &str) -> Option<AnimatedArtwork> {
    let mut found: Vec<(usize, String)> = Vec::new();
    let needle = "https://mvod.itunes.apple.com/";
    let mut offset = 0usize;

    while let Some(rel) = html[offset..].find(needle) {
        let abs = offset + rel;
        let tail = &html[abs..];
        let end_rel = tail
            .find(['"', '\'', '\\', '<', '>', ' ', '\n', '\r', '}'])
            .unwrap_or(tail.len());
        let candidate = &tail[..end_rel];
        if is_valid_m3u8(candidate) && !found.iter().any(|(_, u)| u == candidate) {
            found.push((abs, candidate.to_string()));
        }
        offset = abs + end_rel.max(1);
    }

    if found.is_empty() {
        return None;
    }

    let square_markers = [
        html.find("motionDetailSquare"),
        html.find("motionSquareVideo1x1"),
        html.find("editorial-video--cover"),
    ];
    let tall_markers = [
        html.find("motionDetailTall"),
        html.find("tallVideoArtwork"),
    ];

    let nearest_url = |markers: &[Option<usize>]| -> Option<String> {
        let mut best: Option<(usize, &str)> = None;
        for m in markers.iter().flatten() {
            for (pos, url) in &found {
                // In Apple Music SSR JSON the marker precedes its `"video":"https://...m3u8"` URL,
                // typically within ~1200 bytes.
                if *pos >= *m && pos - m <= 2500 {
                    let dist = pos - m;
                    if best.map(|(bd, _)| dist < bd).unwrap_or(true) {
                        best = Some((dist, url.as_str()));
                    }
                }
            }
        }
        best.map(|(_, u)| u.to_string())
    };

    let mut square_url = nearest_url(&square_markers);
    let mut tall_url = nearest_url(&tall_markers);

    if square_url.is_none() && tall_url.is_none() {
        square_url = found.first().map(|(_, u)| u.clone());
        tall_url = found.get(1).map(|(_, u)| u.clone());
    } else if square_url.is_none() {
        square_url = found
            .iter()
            .find(|(_, u)| tall_url.as_deref() != Some(u.as_str()))
            .map(|(_, u)| u.clone());
    } else if tall_url.is_none() {
        tall_url = found
            .iter()
            .find(|(_, u)| square_url.as_deref() != Some(u.as_str()))
            .map(|(_, u)| u.clone());
    }

    // Extract preview image if embedded near the album page
    let preview_url = None;

    if square_url.is_some() || tall_url.is_some() {
        Some(AnimatedArtwork {
            square_video_url: square_url,
            tall_video_url: tall_url,
            preview_url,
        })
    } else {
        None
    }
}

fn score_itunes_result(
    item: &Value,
    norm_title: &str,
    norm_artist: &str,
    norm_album: Option<&str>,
) -> i32 {
    let t_name = normalize_key_part(item.get("trackName").and_then(|v| v.as_str()).unwrap_or(""));
    let a_name = normalize_key_part(item.get("artistName").and_then(|v| v.as_str()).unwrap_or(""));
    let c_name = normalize_key_part(
        item.get("collectionName")
            .and_then(|v| v.as_str())
            .unwrap_or(""),
    );

    let mut score = 0i32;
    if !norm_artist.is_empty() && (a_name == norm_artist || a_name.contains(norm_artist)) {
        score += 50;
    }
    if !norm_title.is_empty() {
        if t_name == norm_title {
            score += 60;
        } else if t_name.starts_with(norm_title) || t_name.contains(norm_title) {
            score += 30;
        }
    }
    if let Some(alb) = norm_album {
        if !alb.is_empty() {
            if c_name == alb {
                score += 80;
            } else if c_name.contains(alb) || alb.contains(&c_name) {
                score += 45;
            }
        }
    }
    // Prefer full albums over remix singles unless user explicitly asked for a remix
    for noise in ["remix", "karaoke", "tribute", "acoustic", "instrumental", "live"] {
        let wants = norm_title.contains(noise)
            || norm_album.map(|a| a.contains(noise)).unwrap_or(false);
        if !wants && (t_name.contains(noise) || c_name.contains(noise)) {
            score -= 55;
        }
    }
    if c_name.ends_with("single") {
        score -= 10;
    }
    score
}

pub async fn fetch_animated_artwork(
    client: &InnerTubeClient,
    storage: &Storage,
    title: &str,
    artist: &str,
    album_title: Option<&str>,
) -> Option<AnimatedArtwork> {
    let cleaned_title = clean_title(title);
    let prim_artist = primary_artist_name(artist);
    if cleaned_title.trim().is_empty() && album_title.map(str::trim).unwrap_or("").is_empty() {
        return None;
    }

    let cache_key = build_artwork_cache_key(&cleaned_title, &prim_artist, album_title);
    if let Ok(Some(cached)) = storage.get_cached_animated_artwork(&cache_key) {
        return cached;
    }

    let search_term = if let Some(alb) = album_title.map(str::trim).filter(|s| !s.is_empty()) {
        format!("{prim_artist} {alb}")
    } else {
        format!("{prim_artist} {cleaned_title}")
    };

    let mut search_url = match url::Url::parse("https://itunes.apple.com/search") {
        Ok(u) => u,
        Err(_) => return None,
    };
    search_url
        .query_pairs_mut()
        .append_pair("term", search_term.trim())
        .append_pair("media", "music")
        .append_pair("entity", "song")
        .append_pair("limit", "6");

    let resp = client
        .http()
        .get(search_url)
        .timeout(SEARCH_TIMEOUT)
        .header("User-Agent", DESKTOP_UA)
        .send()
        .await
        .ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let json: Value = resp.json().await.ok()?;
    let results = json.get("results").and_then(|v| v.as_array())?;

    let norm_t = normalize_key_part(&cleaned_title);
    let norm_a = normalize_key_part(&prim_artist);
    let norm_alb = album_title
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(normalize_key_part);

    let mut ranked: Vec<(i32, u64)> = results
        .iter()
        .filter_map(|it| {
            let cid = it.get("collectionId").and_then(|v| v.as_u64())?;
            let sc = score_itunes_result(it, &norm_t, &norm_a, norm_alb.as_deref());
            Some((sc, cid))
        })
        .collect();
    ranked.sort_by_key(|a| std::cmp::Reverse(a.0));

    let mut unique_ids: Vec<u64> = Vec::new();
    for (_, cid) in ranked {
        if !unique_ids.contains(&cid) {
            unique_ids.push(cid);
            if unique_ids.len() >= 2 {
                break;
            }
        }
    }

    let mut found_artwork: Option<AnimatedArtwork> = None;
    for cid in unique_ids {
        let page_url = format!("https://music.apple.com/us/album/{cid}");
        let Ok(page_resp) = client
            .http()
            .get(&page_url)
            .timeout(PAGE_TIMEOUT)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .send()
            .await
        else {
            continue;
        };
        if !page_resp.status().is_success() {
            continue;
        }
        let Ok(html) = page_resp.text().await else {
            continue;
        };
        if let Some(art) = parse_apple_music_motion_urls(&html) {
            found_artwork = Some(art);
            break;
        }
    }

    let _ = storage.put_cached_animated_artwork(&cache_key, found_artwork.as_ref());
    found_artwork
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_parse_apple_music_motion_urls_square_and_tall() {
        let sample = r#"
        {"motionDetailSquare":{"previewFrame":{"url":"https://is1-ssl.mzstatic.com/a.png"},"video":"https://mvod.itunes.apple.com/itunes-assets/HLSMusic126/v4/0e/66/6b/0e666b3f/P359476169_default.m3u8"},
         "tallVideoArtwork":{"dictionary":{"motionDetailTall":{"previewFrame":{"url":"https://is1-ssl.mzstatic.com/b.png"},"video":"https://mvod.itunes.apple.com/itunes-assets/HLSMusic126/v4/27/ba/32/27ba3284/P359475901_default.m3u8"}}}}
        "#;
        let parsed = parse_apple_music_motion_urls(sample).expect("should parse motion URLs");
        assert_eq!(
            parsed.square_video_url.as_deref(),
            Some("https://mvod.itunes.apple.com/itunes-assets/HLSMusic126/v4/0e/66/6b/0e666b3f/P359476169_default.m3u8")
        );
        assert_eq!(
            parsed.tall_video_url.as_deref(),
            Some("https://mvod.itunes.apple.com/itunes-assets/HLSMusic126/v4/27/ba/32/27ba3284/P359475901_default.m3u8")
        );
    }

    #[test]
    fn test_parse_apple_music_motion_urls_none_when_static() {
        let sample = r#"<html><body><img src="https://is1-ssl.mzstatic.com/static.jpg" /></body></html>"#;
        assert!(parse_apple_music_motion_urls(sample).is_none());
    }
}
