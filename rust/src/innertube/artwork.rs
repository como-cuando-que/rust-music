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

/// Parses an Apple Music HLS master `.m3u8` and picks the best mobile-friendly AVC (H.264) SDR
/// video variant (preferring 450..=768px for crisp quality at ~2-5 MB offline footprint).
pub fn pick_best_avc_variant_m3u8(master_m3u8: &str) -> Option<String> {
    let lines: Vec<&str> = master_m3u8.lines().map(str::trim).collect();
    let mut best: Option<(i32, i32, String)> = None; // (score, -avg_bw, url)

    let parse_attr_u64 = |attrs: &str, key: &str| -> Option<u64> {
        let needle = format!("{key}=");
        let pos = attrs.find(&needle)?;
        let rest = &attrs[pos + needle.len()..];
        let val = rest.split(',').next()?.trim().trim_matches('"');
        val.parse::<u64>().ok()
    };

    let parse_resolution = |attrs: &str| -> Option<(u32, u32)> {
        let pos = attrs.find("RESOLUTION=")?;
        let rest = &attrs[pos + "RESOLUTION=".len()..];
        let val = rest.split(',').next()?.trim().trim_matches('"');
        let (w_s, h_s) = val.split_once('x')?;
        Some((w_s.parse().ok()?, h_s.parse().ok()?))
    };

    let mut i = 0usize;
    while i < lines.len() {
        let line = lines[i];
        if let Some(attrs) = line.strip_prefix("#EXT-X-STREAM-INF:") {
            let mut j = i + 1;
            while j < lines.len() && (lines[j].is_empty() || lines[j].starts_with('#')) {
                j += 1;
            }
            if j < lines.len() {
                let candidate_url = lines[j];
                if !candidate_url.contains("iframe")
                    && !candidate_url.contains("trickPlay")
                    && candidate_url.contains(".m3u8")
                {
                    let mut score = 0i32;
                    let is_avc = attrs.contains("avc1");
                    let is_hevc = attrs.contains("hvc1") || attrs.contains("hev1");
                    let is_sdr = attrs.contains("VIDEO-RANGE=SDR") || !attrs.contains("VIDEO-RANGE=");
                    if is_avc {
                        score += 100;
                    } else if is_hevc {
                        score -= 40;
                    }
                    if is_sdr {
                        score += 40;
                    }
                    if let Some((w, h)) = parse_resolution(attrs) {
                        let min_dim = w.min(h);
                        let max_dim = w.max(h);
                        if (450..=768).contains(&min_dim) && max_dim <= 1024 {
                            score += 60;
                        } else if (360..=449).contains(&min_dim) {
                            score += 35;
                        } else if max_dim <= 1280 {
                            score += 20;
                        } else {
                            score -= 30; // avoid 2160x2160 4K files for offline mobile
                        }
                    }
                    let avg_bw = parse_attr_u64(attrs, "AVERAGE-BANDWIDTH")
                        .or_else(|| parse_attr_u64(attrs, "BANDWIDTH"))
                        .unwrap_or(2_000_000) as i64;
                    // Prefer compact ~800kbps-2.5Mbps stream when tied
                    let bw_tie = if avg_bw <= 2_500_000 {
                        -(avg_bw / 1000) as i32
                    } else {
                        -((avg_bw / 500) as i32)
                    };
                    if best
                        .as_ref()
                        .map(|(bs, bbw, _)| score > *bs || (score == *bs && bw_tie > *bbw))
                        .unwrap_or(true)
                    {
                        best = Some((score, bw_tie, candidate_url.to_string()));
                    }
                }
                i = j + 1;
                continue;
            }
        }
        i += 1;
    }

    best.map(|(_, _, u)| u)
}

/// Extracts the direct fragmented `.mp4` URI referenced by `#EXT-X-MAP:URI="..."`
/// (or the first `.mp4` segment line) inside an HLS media playlist, resolved against `variant_url`.
pub fn extract_mp4_uri_from_variant(variant_url: &str, variant_m3u8: &str) -> Option<String> {
    let base = url::Url::parse(variant_url).ok()?;
    for raw in variant_m3u8.lines() {
        let line = raw.trim();
        if line.starts_with("#EXT-X-MAP:") {
            if let Some(pos) = line.find("URI=\"") {
                let tail = &line[pos + 5..];
                if let Some(end) = tail.find('"') {
                    let rel = &tail[..end];
                    if !rel.is_empty() {
                        return base.join(rel).ok().map(|u| u.to_string());
                    }
                }
            }
        }
    }
    for raw in variant_m3u8.lines() {
        let line = raw.trim();
        if !line.is_empty() && !line.starts_with('#') && line.contains(".mp4") {
            return base.join(line).ok().map(|u| u.to_string());
        }
    }
    None
}

/// Resolves an Apple Music HLS master `.m3u8` URL into a direct, DRM-free fragmented `.mp4`
/// video URL suitable for offline storage and looping ExoPlayer playback.
pub async fn resolve_animated_artwork_mp4_url(
    client: &InnerTubeClient,
    master_m3u8_url: &str,
) -> Option<String> {
    let trimmed = master_m3u8_url.trim();
    if !is_valid_m3u8(trimmed) {
        return None;
    }
    let master_resp = client
        .http()
        .get(trimmed)
        .timeout(SEARCH_TIMEOUT)
        .header("User-Agent", DESKTOP_UA)
        .send()
        .await
        .ok()?;
    if !master_resp.status().is_success() {
        return None;
    }
    let master_body = master_resp.text().await.ok()?;
    let variant_url = pick_best_avc_variant_m3u8(&master_body)?;

    let variant_resp = client
        .http()
        .get(&variant_url)
        .timeout(PAGE_TIMEOUT)
        .header("User-Agent", DESKTOP_UA)
        .send()
        .await
        .ok()?;
    if !variant_resp.status().is_success() {
        return None;
    }
    let variant_body = variant_resp.text().await.ok()?;
    extract_mp4_uri_from_variant(&variant_url, &variant_body)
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

    #[test]
    fn test_pick_best_avc_variant_and_extract_mp4() {
        let master = r#"#EXTM3U
#EXT-X-VERSION:7
#EXT-X-I-FRAME-STREAM-INF:AVERAGE-BANDWIDTH=419611,BANDWIDTH=503700,VIDEO-RANGE=SDR,CODECS="avc1.64001f",RESOLUTION=486x486,URI="https://mvod.itunes.apple.com/if.m3u8"
#EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=1859556,BANDWIDTH=2177387,VIDEO-RANGE=SDR,CODECS="hvc1.2.20000000.L123.B0",RESOLUTION=768x768
https://mvod.itunes.apple.com/path/hevc_768.m3u8
#EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=14262650,BANDWIDTH=19006068,VIDEO-RANGE=SDR,CODECS="avc1.640032",RESOLUTION=2160x2160
https://mvod.itunes.apple.com/path/avc_2160.m3u8
#EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=766942,BANDWIDTH=887529,VIDEO-RANGE=SDR,CODECS="avc1.64001f",RESOLUTION=486x486
https://mvod.itunes.apple.com/path/P359476169_Anull_video_gr210_sdr_486x486.m3u8
"#;
        let picked = pick_best_avc_variant_m3u8(master).expect("should pick AVC 486x486");
        assert_eq!(
            picked,
            "https://mvod.itunes.apple.com/path/P359476169_Anull_video_gr210_sdr_486x486.m3u8"
        );

        let variant = r#"#EXTM3U
#EXT-X-VERSION:7
#EXT-X-MAP:URI="P359476169_Anull_video_gr210_sdr_486x486-.mp4",BYTERANGE="897@0"
#EXTINF:4.56667,
#EXT-X-BYTERANGE:506631@897
P359476169_Anull_video_gr210_sdr_486x486-.mp4
#EXT-X-ENDLIST
"#;
        let mp4 = extract_mp4_uri_from_variant(&picked, variant).expect("should extract mp4");
        assert_eq!(
            mp4,
            "https://mvod.itunes.apple.com/path/P359476169_Anull_video_gr210_sdr_486x486-.mp4"
        );
    }
}
