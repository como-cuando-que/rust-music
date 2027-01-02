use crate::innertube::parser::join_runs;
use crate::innertube::InnerTubeClient;
use crate::models::{
    LyricLine, LyricWord, LyricsProviderCandidate, LyricsQueryOptions, LyricsResult, YtMusicError,
};
use base64::engine::general_purpose::STANDARD as BASE64_STD;
use base64::Engine as _;
use parking_lot::RwLock;
use serde_json::Value;
use std::collections::HashMap;
use std::time::Duration;

const APP_UA: &str = "YTMusicRust/0.2.0 (Android; BetterLyrics-compatible)";
const HTTP_TIMEOUT: Duration = Duration::from_secs(6);
const SUB_HTTP_TIMEOUT: Duration = Duration::from_millis(3200);
const PROBE_PROVIDER_TIMEOUT: Duration = Duration::from_millis(4500);

pub const DEFAULT_PROVIDER_ORDER: &[&str] = &[
    "paxsenix_apple",
    "lrcred",
    "betterlyrics_api",
    "lrclib",
    "kugou",
    "netease",
    "simpmusic",
    "paxsenix_ext",
    "ytmusic",
];

pub fn default_lyrics_options() -> LyricsQueryOptions {
    LyricsQueryOptions {
        enabled_providers: DEFAULT_PROVIDER_ORDER.iter().map(|s| s.to_string()).collect(),
        paxsenix_api_key: None,
        betterlyrics_api_url: None,
        betterlyrics_api_key: None,
        simpmusic_api_url: None,
    }
}

pub struct LyricsCache {
    entries: RwLock<HashMap<(String, String), LyricsResult>>,
    provider_probes: RwLock<HashMap<(String, String), Option<LyricsResult>>>,
    manual_overrides: RwLock<HashMap<String, LyricsResult>>,
    isrc_cache: RwLock<HashMap<String, Vec<String>>>,
}

impl LyricsCache {
    pub fn new() -> Self {
        Self {
            entries: RwLock::new(HashMap::new()),
            provider_probes: RwLock::new(HashMap::new()),
            manual_overrides: RwLock::new(HashMap::new()),
            isrc_cache: RwLock::new(HashMap::new()),
        }
    }

    pub fn probe_key(video_id: &str, title: &str, artist: &str) -> String {
        let vid = video_id.trim();
        if !vid.is_empty() {
            format!("v:{vid}")
        } else {
            format!(
                "q:{}|{}",
                title.trim().to_lowercase(),
                artist.trim().to_lowercase()
            )
        }
    }

    pub fn get(&self, video_id: &str, signature: &str) -> Option<LyricsResult> {
        self.entries
            .read()
            .get(&(video_id.to_string(), signature.to_string()))
            .cloned()
    }

    pub fn put(&self, video_id: &str, signature: &str, result: LyricsResult) {
        self.entries
            .write()
            .insert((video_id.to_string(), signature.to_string()), result);
    }

    pub fn get_provider_probe(
        &self,
        probe_key: &str,
        provider_id: &str,
    ) -> Option<Option<LyricsResult>> {
        self.provider_probes
            .read()
            .get(&(probe_key.to_string(), provider_id.to_string()))
            .cloned()
    }

    pub fn put_provider_probe(
        &self,
        probe_key: &str,
        provider_id: &str,
        result: Option<LyricsResult>,
    ) {
        self.provider_probes
            .write()
            .insert((probe_key.to_string(), provider_id.to_string()), result);
    }

    pub fn get_manual(&self, video_id: &str) -> Option<LyricsResult> {
        self.manual_overrides.read().get(video_id).cloned()
    }

    pub fn put_manual(&self, video_id: &str, result: LyricsResult) {
        self.manual_overrides
            .write()
            .insert(video_id.to_string(), result);
    }

    pub fn clear_manual(&self, video_id: &str) {
        self.manual_overrides.write().remove(video_id);
    }

    pub fn get_isrcs(&self, key: &str) -> Option<Vec<String>> {
        self.isrc_cache.read().get(key).cloned()
    }

    pub fn put_isrcs(&self, key: &str, isrcs: Vec<String>) {
        self.isrc_cache.write().insert(key.to_string(), isrcs);
    }

    pub fn clear(&self) {
        self.entries.write().clear();
        self.provider_probes.write().clear();
        self.manual_overrides.write().clear();
        self.isrc_cache.write().clear();
    }
}

impl Default for LyricsCache {
    fn default() -> Self {
        Self::new()
    }
}

fn provider_display_name(id: &str) -> &'static str {
    match id {
        "paxsenix_apple" => "PaxSenix • Apple Music",
        "lrcred" => "LRC.red • BetterLyrics",
        "lrclib" => "LRCLIB",
        "kugou" => "KuGou Music",
        "netease" => "NetEase 163",
        "ytmusic" => "YouTube Music",
        "betterlyrics_api" => "BetterLyrics API",
        "simpmusic" => "SimpMusic",
        "paxsenix_ext" => "PaxSenix • Spotify / Musixmatch",
        _ => "Fuente desconocida",
    }
}

fn options_signature(opts: &LyricsQueryOptions) -> String {
    let providers = opts.enabled_providers.join(",");
    let has_px = opts
        .paxsenix_api_key
        .as_deref()
        .map(|s| !s.trim().is_empty())
        .unwrap_or(false);
    let bl_url = opts.betterlyrics_api_url.as_deref().unwrap_or("");
    let has_bl_key = opts
        .betterlyrics_api_key
        .as_deref()
        .map(|s| !s.trim().is_empty())
        .unwrap_or(false);
    let sm_url = opts.simpmusic_api_url.as_deref().unwrap_or("");
    format!("{providers}|px:{has_px}|bl:{bl_url}:{has_bl_key}|sm:{sm_url}")
}

pub fn clean_title(title: &str) -> String {
    let mut out = String::with_capacity(title.len());
    let chars: Vec<char> = title.chars().collect();
    let mut i = 0;
    while i < chars.len() {
        let c = chars[i];
        if c == '(' || c == '[' {
            let close = if c == '(' { ')' } else { ']' };
            if let Some(rel_end) = chars[i + 1..].iter().position(|&x| x == close) {
                let end = i + 1 + rel_end;
                let inner: String = chars[i + 1..end].iter().collect();
                let lower = inner.to_lowercase();
                let is_noise = lower.contains("official")
                    || lower.contains("video")
                    || lower.contains("vídeo")
                    || lower.contains("audio")
                    || lower.contains("lyric")
                    || lower.contains("letra")
                    || lower.contains("feat.")
                    || lower.contains("ft.")
                    || lower.starts_with("con ")
                    || lower.contains("remaster")
                    || lower.contains("hd")
                    || lower.contains("4k")
                    || lower.contains("visualizer");
                if is_noise {
                    i = end + 1;
                    continue;
                }
            }
        }
        out.push(c);
        i += 1;
    }
    out.split_whitespace().collect::<Vec<_>>().join(" ")
}

pub(crate) fn primary_artist_name(artist: &str) -> String {
    artist
        .split([',', '&', '•'])
        .next()
        .unwrap_or(artist)
        .trim()
        .to_string()
}

fn plain_to_lines(text: &str) -> Vec<LyricLine> {
    text.lines()
        .map(|l| LyricLine {
            time_ms: None,
            end_ms: None,
            text: l.trim_end().to_string(),
            words: vec![],
        })
        .collect()
}

fn fill_line_end_times(lines: &mut [LyricLine]) {
    for i in 0..lines.len() {
        if lines[i].end_ms.is_none() {
            if let Some(next_start) = lines.get(i + 1).and_then(|n| n.time_ms) {
                if let Some(cur_start) = lines[i].time_ms {
                    if next_start > cur_start {
                        lines[i].end_ms = Some(next_start);
                    }
                }
            }
        }
    }
}

fn parse_lrc_timestamp(tag: &str) -> Option<u64> {
    let (mins_s, secs_s) = tag.split_once(':')?;
    let mins: u64 = mins_s.trim().parse().ok()?;
    let (whole_s, frac_s) = if let Some((w, f)) = secs_s.split_once('.') {
        (w, f)
    } else if let Some((w, f)) = secs_s.split_once(':') {
        (w, f)
    } else {
        (secs_s, "0")
    };
    let secs: u64 = whole_s.trim().parse().ok()?;
    let frac_trim = frac_s.trim();
    let frac_ms: u64 = match frac_trim.len() {
        0 => 0,
        1 => frac_trim.parse::<u64>().ok()? * 100,
        2 => frac_trim.parse::<u64>().ok()? * 10,
        _ => frac_trim[..3].parse::<u64>().ok()?,
    };
    Some(mins * 60_000 + secs * 1_000 + frac_ms)
}

/// Parses inline enhanced LRC word tags like `<00:12.34>Hello <00:12.80>world`.
fn parse_enhanced_lrc_words(text: &str, line_start_ms: u64) -> (String, Vec<LyricWord>) {
    if !text.contains('<') || !text.contains('>') {
        return (text.trim().to_string(), vec![]);
    }
    let mut raw_tokens: Vec<(u64, String)> = Vec::new();
    let mut cur_ts = line_start_ms;
    let mut buf = String::new();
    let mut rest = text;
    let mut found_tag = false;

    while let Some(lt) = rest.find('<') {
        let before = &rest[..lt];
        buf.push_str(before);
        let after_lt = &rest[lt + 1..];
        let Some(gt) = after_lt.find('>') else {
            buf.push('<');
            rest = after_lt;
            continue;
        };
        let tag = &after_lt[..gt];
        if let Some(ts) = parse_lrc_timestamp(tag) {
            if !buf.is_empty() {
                raw_tokens.push((cur_ts, buf.clone()));
                buf.clear();
            }
            cur_ts = ts;
            found_tag = true;
            rest = &after_lt[gt + 1..];
        } else {
            buf.push('<');
            buf.push_str(tag);
            buf.push('>');
            rest = &after_lt[gt + 1..];
        }
    }
    buf.push_str(rest);
    if !buf.is_empty() {
        raw_tokens.push((cur_ts, buf));
    }

    if !found_tag {
        return (text.trim().to_string(), vec![]);
    }

    let mut words: Vec<LyricWord> = Vec::new();
    let mut plain = String::new();
    for (idx, (ts, chunk)) in raw_tokens.iter().enumerate() {
        let clean = chunk.trim();
        if clean.is_empty() {
            continue;
        }
        let next_ts = raw_tokens
            .get(idx + 1)
            .map(|(nts, _)| *nts)
            .unwrap_or(ts.saturating_add(450));
        let end_ms = next_ts.max(ts.saturating_add(60));
        if !plain.is_empty() && !chunk.starts_with(' ') && !plain.ends_with(' ') {
            plain.push(' ');
        }
        let has_trailing_space = chunk.ends_with(' ');
        plain.push_str(clean);
        if has_trailing_space && idx + 1 < raw_tokens.len() {
            plain.push(' ');
        }
        words.push(LyricWord {
            start_ms: *ts,
            end_ms,
            text: if has_trailing_space {
                format!("{clean} ")
            } else {
                clean.to_string()
            },
            is_part: !has_trailing_space,
        });
    }
    if let Some(last) = words.last_mut() {
        last.is_part = false;
    }
    (plain.trim().to_string(), words)
}

pub fn parse_lrc(lrc: &str) -> Vec<LyricLine> {
    let mut lines: Vec<LyricLine> = Vec::new();
    for raw_line in lrc.lines() {
        let mut rest = raw_line.trim();
        let mut timestamps: Vec<u64> = Vec::new();

        while rest.starts_with('[') {
            let Some(end) = rest.find(']') else { break };
            let tag = &rest[1..end];
            if let Some(ms) = parse_lrc_timestamp(tag) {
                timestamps.push(ms);
                rest = rest[end + 1..].trim_start();
            } else {
                break;
            }
        }

        if timestamps.is_empty() {
            continue;
        }
        let raw_text = rest.trim();
        if raw_text.is_empty() {
            continue;
        }
        for ts in timestamps {
            let (text, words) = parse_enhanced_lrc_words(raw_text, ts);
            if text.is_empty() {
                continue;
            }
            let end_ms = words.last().map(|w| w.end_ms);
            lines.push(LyricLine {
                time_ms: Some(ts),
                end_ms,
                text,
                words,
            });
        }
    }
    lines.sort_by_key(|l| l.time_ms.unwrap_or(0));
    fill_line_end_times(&mut lines);
    lines
}

fn has_word_sync(lines: &[LyricLine]) -> bool {
    lines.iter().any(|l| !l.words.is_empty())
}

// --- Timestamp & XML helpers for TTML ---

fn parse_ttml_time(raw: &str) -> Option<u64> {
    let s = raw.trim();
    if s.is_empty() {
        return None;
    }
    if let Some(ms_s) = s.strip_suffix("ms") {
        let v: f64 = ms_s.trim().parse().ok()?;
        return Some(v.round().max(0.0) as u64);
    }
    if let Some(sec_s) = s.strip_suffix('s') {
        let v: f64 = sec_s.trim().parse().ok()?;
        return Some((v * 1000.0).round().max(0.0) as u64);
    }
    let parts: Vec<&str> = s.split(':').collect();
    match parts.as_slice() {
        [sec_s] => {
            let v: f64 = sec_s.parse().ok()?;
            Some((v * 1000.0).round().max(0.0) as u64)
        }
        [min_s, sec_s] => {
            let m: u64 = min_s.parse().ok()?;
            let sec: f64 = sec_s.parse().ok()?;
            Some(m * 60_000 + (sec * 1000.0).round().max(0.0) as u64)
        }
        [hr_s, min_s, sec_s] => {
            let h: u64 = hr_s.parse().ok()?;
            let m: u64 = min_s.parse().ok()?;
            let sec: f64 = sec_s.parse().ok()?;
            Some(h * 3_600_000 + m * 60_000 + (sec * 1000.0).round().max(0.0) as u64)
        }
        _ => None,
    }
}

fn decode_xml_entities(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut rest = input;
    while let Some(amp) = rest.find('&') {
        out.push_str(&rest[..amp]);
        let after = &rest[amp + 1..];
        if let Some(semi) = after.find(';') {
            let entity = &after[..semi];
            let decoded = match entity {
                "amp" => Some("&".to_string()),
                "lt" => Some("<".to_string()),
                "gt" => Some(">".to_string()),
                "quot" => Some("\"".to_string()),
                "apos" => Some("'".to_string()),
                "nbsp" => Some(" ".to_string()),
                e if e.starts_with("#x") || e.starts_with("#X") => u32::from_str_radix(&e[2..], 16)
                    .ok()
                    .and_then(char::from_u32)
                    .map(|c| c.to_string()),
                e if e.starts_with('#') => e[1..]
                    .parse::<u32>()
                    .ok()
                    .and_then(char::from_u32)
                    .map(|c| c.to_string()),
                _ => None,
            };
            if let Some(d) = decoded {
                out.push_str(&d);
                rest = &after[semi + 1..];
                continue;
            }
        }
        out.push('&');
        rest = after;
    }
    out.push_str(rest);
    out
}

fn extract_xml_attr(attrs: &str, name: &str) -> Option<String> {
    let bytes = attrs.as_bytes();
    let mut i = 0;
    while i < bytes.len() {
        while i < bytes.len() && bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        let key_start = i;
        while i < bytes.len() && bytes[i] != b'=' && !bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        let key = &attrs[key_start..i];
        while i < bytes.len() && bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        if i >= bytes.len() || bytes[i] != b'=' {
            continue;
        }
        i += 1; // '='
        while i < bytes.len() && bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        if i >= bytes.len() {
            break;
        }
        let quote = bytes[i];
        if quote == b'"' || quote == b'\'' {
            i += 1;
            let val_start = i;
            while i < bytes.len() && bytes[i] != quote {
                i += 1;
            }
            let val = &attrs[val_start..i];
            if i < bytes.len() {
                i += 1;
            }
            if key == name {
                return Some(decode_xml_entities(val));
            }
        } else {
            let val_start = i;
            while i < bytes.len() && !bytes[i].is_ascii_whitespace() {
                i += 1;
            }
            let val = &attrs[val_start..i];
            if key == name {
                return Some(decode_xml_entities(val));
            }
        }
    }
    None
}

fn strip_tags_decoded(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut in_tag = false;
    for c in input.chars() {
        match c {
            '<' => in_tag = true,
            '>' => in_tag = false,
            _ if !in_tag => out.push(c),
            _ => {}
        }
    }
    decode_xml_entities(&out)
}

pub fn parse_ttml(xml: &str) -> Vec<LyricLine> {
    let mut lines: Vec<LyricLine> = Vec::new();
    let mut cursor = xml;

    while let Some(rel_start) = cursor.find("<p") {
        let after_p = &cursor[rel_start + 2..];
        let next_ch = after_p.chars().next();
        if !matches!(next_ch, Some(' ') | Some('\t') | Some('\n') | Some('\r') | Some('>')) {
            cursor = after_p;
            continue;
        }
        let Some(tag_end) = after_p.find('>') else {
            break;
        };
        let attrs = &after_p[..tag_end];
        if attrs.trim_end().ends_with('/') {
            cursor = &after_p[tag_end + 1..];
            continue;
        }
        let body_start = &after_p[tag_end + 1..];
        let Some(close_rel) = body_start.find("</p>") else {
            break;
        };
        let inner = &body_start[..close_rel];
        cursor = &body_start[close_rel + 4..];

        let line_begin = extract_xml_attr(attrs, "begin").and_then(|s| parse_ttml_time(&s));
        let line_end = extract_xml_attr(attrs, "end").and_then(|s| parse_ttml_time(&s));

        // Parse inner <span begin="..." end="...">...</span> tokens
        let mut words: Vec<LyricWord> = Vec::new();
        let mut plain = String::new();
        let mut span_cursor = inner;
        let mut saw_timed_span = false;

        while let Some(sp_idx) = span_cursor.find("<span") {
            let between = &span_cursor[..sp_idx];
            if !between.is_empty() {
                let txt = strip_tags_decoded(between);
                if !txt.is_empty() {
                    if txt.chars().all(|c| c.is_whitespace()) {
                        if let Some(last) = words.last_mut() {
                            last.is_part = false;
                            if !last.text.ends_with(' ') {
                                last.text.push(' ');
                            }
                        }
                        if !plain.is_empty() && !plain.ends_with(' ') {
                            plain.push(' ');
                        }
                    } else {
                        plain.push_str(&txt);
                    }
                }
            }
            let after_sp = &span_cursor[sp_idx + 5..];
            let Some(sp_tag_end) = after_sp.find('>') else {
                break;
            };
            let sp_attrs = &after_sp[..sp_tag_end];
            if sp_attrs.trim_end().ends_with('/') {
                span_cursor = &after_sp[sp_tag_end + 1..];
                continue;
            }
            let sp_body = &after_sp[sp_tag_end + 1..];
            let Some(sp_close) = sp_body.find("</span>") else {
                span_cursor = sp_body;
                continue;
            };
            let sp_inner = &sp_body[..sp_close];
            let sp_role = extract_xml_attr(sp_attrs, "ttm:role");
            span_cursor = &sp_body[sp_close + 7..];

            if sp_role.as_deref() == Some("x-bg") {
                continue;
            }
            let w_text = strip_tags_decoded(sp_inner);
            if w_text.is_empty() {
                continue;
            }
            let w_begin = extract_xml_attr(sp_attrs, "begin").and_then(|s| parse_ttml_time(&s));
            let w_end = extract_xml_attr(sp_attrs, "end").and_then(|s| parse_ttml_time(&s));
            if let (Some(b), Some(e)) = (w_begin, w_end) {
                saw_timed_span = true;
                let trimmed = w_text.trim();
                if !trimmed.is_empty() {
                    let next_starts_ws = span_cursor
                        .chars()
                        .next()
                        .map(|c| c.is_whitespace())
                        .unwrap_or(true);
                    let trailing_ws = w_text.ends_with(' ') || next_starts_ws;
                    let is_part = !trailing_ws;
                    if w_text.starts_with(' ') && !plain.is_empty() && !plain.ends_with(' ') {
                        plain.push(' ');
                    }
                    plain.push_str(trimmed);
                    if trailing_ws {
                        plain.push(' ');
                    }
                    words.push(LyricWord {
                        start_ms: b,
                        end_ms: e.max(b),
                        text: if trailing_ws {
                            format!("{trimmed} ")
                        } else {
                            trimmed.to_string()
                        },
                        is_part,
                    });
                }
            } else {
                plain.push_str(&w_text);
            }
        }
        if !span_cursor.is_empty() {
            let tail = strip_tags_decoded(span_cursor);
            plain.push_str(&tail);
        }

        let clean_text = if saw_timed_span {
            plain.split_whitespace().collect::<Vec<_>>().join(" ")
        } else {
            strip_tags_decoded(inner)
                .split_whitespace()
                .collect::<Vec<_>>()
                .join(" ")
        };
        if clean_text.is_empty() {
            continue;
        }
        if let Some(last) = words.last_mut() {
            last.is_part = false;
        }
        let eff_start = line_begin.or_else(|| words.first().map(|w| w.start_ms));
        let eff_end = line_end.or_else(|| words.last().map(|w| w.end_ms));
        lines.push(LyricLine {
            time_ms: eff_start,
            end_ms: eff_end,
            text: clean_text,
            words: if saw_timed_span { words } else { vec![] },
        });
    }

    lines.sort_by_key(|l| l.time_ms.unwrap_or(0));
    fill_line_end_times(&mut lines);
    lines
}

// --- PaxSenix Apple Music syllable JSON parser ---

pub fn parse_paxsenix_apple_json(json: &Value) -> Vec<LyricLine> {
    let Some(content) = json.get("content").and_then(|v| v.as_array()) else {
        return vec![];
    };
    let mut lines: Vec<LyricLine> = Vec::new();
    for item in content {
        let line_start = item.get("timestamp").and_then(|v| v.as_u64());
        let line_end = item.get("endtime").and_then(|v| v.as_u64());
        let mut words: Vec<LyricWord> = Vec::new();
        let mut full_text = String::new();

        if let Some(parts) = item.get("text").and_then(|v| v.as_array()) {
            for p in parts {
                let Some(tok) = p.get("text").and_then(|v| v.as_str()) else {
                    continue;
                };
                if tok.is_empty() {
                    continue;
                }
                let is_part = p.get("part").and_then(|v| v.as_bool()).unwrap_or(false);
                let w_start = p.get("timestamp").and_then(|v| v.as_u64()).or(line_start);
                let w_end = p
                    .get("endtime")
                    .and_then(|v| v.as_u64())
                    .or(line_end)
                    .or(w_start);
                full_text.push_str(tok);
                if !is_part && !tok.ends_with(' ') {
                    full_text.push(' ');
                }
                if let (Some(ws), Some(we)) = (w_start, w_end) {
                    words.push(LyricWord {
                        start_ms: ws,
                        end_ms: we.max(ws),
                        text: if !is_part && !tok.ends_with(' ') {
                            format!("{tok} ")
                        } else {
                            tok.to_string()
                        },
                        is_part,
                    });
                }
            }
        } else if let Some(tok) = item.get("text").and_then(|v| v.as_str()) {
            full_text.push_str(tok);
        }

        let clean = full_text.split_whitespace().collect::<Vec<_>>().join(" ");
        if clean.is_empty() {
            continue;
        }
        if let Some(last) = words.last_mut() {
            last.is_part = false;
        }
        lines.push(LyricLine {
            time_ms: line_start.or_else(|| words.first().map(|w| w.start_ms)),
            end_ms: line_end.or_else(|| words.last().map(|w| w.end_ms)),
            text: clean,
            words,
        });
    }
    lines.sort_by_key(|l| l.time_ms.unwrap_or(0));
    fill_line_end_times(&mut lines);
    lines
}

// --- NetEase YRC word-synced parser ---

pub fn parse_netease_yrc(yrc: &str) -> Vec<LyricLine> {
    let mut lines: Vec<LyricLine> = Vec::new();
    for raw in yrc.lines() {
        let trimmed = raw.trim();
        if !trimmed.starts_with('[') {
            continue;
        }
        let Some(bracket_end) = trimmed.find(']') else {
            continue;
        };
        let header = &trimmed[1..bracket_end];
        let Some((start_s, dur_s)) = header.split_once(',') else {
            continue;
        };
        let Ok(line_start) = start_s.trim().parse::<u64>() else {
            continue;
        };
        let Ok(line_dur) = dur_s.trim().parse::<u64>() else {
            continue;
        };
        let mut rest = &trimmed[bracket_end + 1..];
        let mut words: Vec<LyricWord> = Vec::new();
        let mut full_text = String::new();

        while let Some(open) = rest.find('(') {
            let after_open = &rest[open + 1..];
            let Some(close) = after_open.find(')') else {
                break;
            };
            let meta = &after_open[..close];
            let after_close = &after_open[close + 1..];
            let next_open = after_close.find('(').unwrap_or(after_close.len());
            let word_text = &after_close[..next_open];
            rest = &after_close[next_open..];

            let mut nums = meta.split(',');
            let (Some(ws_s), Some(wd_s)) = (nums.next(), nums.next()) else {
                continue;
            };
            let Ok(ws) = ws_s.trim().parse::<u64>() else {
                continue;
            };
            let Ok(wd) = wd_s.trim().parse::<u64>() else {
                continue;
            };
            if word_text.is_empty() {
                continue;
            }
            full_text.push_str(word_text);
            let is_part = !word_text.ends_with(' ');
            words.push(LyricWord {
                start_ms: ws,
                end_ms: ws.saturating_add(wd),
                text: word_text.to_string(),
                is_part,
            });
        }

        let clean = full_text.split_whitespace().collect::<Vec<_>>().join(" ");
        if clean.is_empty() {
            continue;
        }
        if let Some(last) = words.last_mut() {
            last.is_part = false;
        }
        lines.push(LyricLine {
            time_ms: Some(line_start),
            end_ms: Some(line_start.saturating_add(line_dur)),
            text: clean,
            words,
        });
    }
    lines.sort_by_key(|l| l.time_ms.unwrap_or(0));
    fill_line_end_times(&mut lines);
    lines
}

fn duration_diff_ms(want_ms: Option<u64>, got_ms: Option<u64>) -> u64 {
    match (want_ms, got_ms) {
        (Some(w), Some(g)) => w.abs_diff(g),
        _ => 0,
    }
}

// --- Provider 1: PaxSenix Apple Music (Public, syllable-synced) ---

async fn try_paxsenix_apple(
    client: &InnerTubeClient,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
) -> Option<LyricsResult> {
    let cleaned_title = clean_title(title);
    let prim_artist = primary_artist_name(artist);
    let query = format!("{prim_artist} {cleaned_title}").trim().to_string();

    let mut search_url = url::Url::parse("https://itunes.apple.com/search").ok()?;
    search_url
        .query_pairs_mut()
        .append_pair("term", &query)
        .append_pair("entity", "song")
        .append_pair("limit", "5");

    let search_json: Value = client
        .http()
        .get(search_url)
        .timeout(HTTP_TIMEOUT)
        .header("User-Agent", APP_UA)
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;

    let results = search_json.get("results")?.as_array()?;
    let mut ranked: Vec<(u64, u64)> = results
        .iter()
        .filter_map(|it| {
            let track_id = it.get("trackId")?.as_u64()?;
            let got_dur = it.get("trackTimeMillis").and_then(|v| v.as_u64());
            let diff = duration_diff_ms(duration_ms, got_dur);
            if duration_ms.is_some() && diff > 25_000 {
                return None;
            }
            Some((diff, track_id))
        })
        .collect();
    ranked.sort_by_key(|(d, _)| *d);

    for (_, track_id) in ranked.into_iter().take(2) {
        let lyr_url = format!("https://lyrics.paxsenix.org/apple-music/lyrics?id={track_id}");
        let Ok(resp) = client
            .http()
            .get(&lyr_url)
            .timeout(HTTP_TIMEOUT)
            .header("User-Agent", APP_UA)
            .send()
            .await
        else {
            continue;
        };
        if !resp.status().is_success() {
            continue;
        }
        let Ok(json) = resp.json::<Value>().await else {
            continue;
        };
        let lines = parse_paxsenix_apple_json(&json);
        if !lines.is_empty() {
            let synced = lines.iter().any(|l| l.time_ms.is_some());
            let word_synced = has_word_sync(&lines);
            return Some(LyricsResult {
                lines,
                is_synced: synced,
                is_word_synced: word_synced,
                source: "PaxSenix • Apple Music".to_string(),
            });
        }
    }
    None
}

// --- Provider 2: LRC.red / BetterLyrics Catalog (Public, ISRC -> TTML/LRC) ---

async fn fetch_deezer_isrc(client: &InnerTubeClient, dz_id: u64) -> Option<String> {
    let track_url = format!("https://api.deezer.com/track/{dz_id}");
    let resp = client
        .http()
        .get(&track_url)
        .timeout(SUB_HTTP_TIMEOUT)
        .header("User-Agent", APP_UA)
        .send()
        .await
        .ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let dz_json = resp.json::<Value>().await.ok()?;
    dz_json
        .get("isrc")
        .and_then(|v| v.as_str())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
}

async fn try_lrcred(
    client: &InnerTubeClient,
    cache: &LyricsCache,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
) -> Option<LyricsResult> {
    let cleaned_title = clean_title(title);
    let prim_artist = primary_artist_name(artist);
    let isrc_key = format!(
        "{}|{}",
        prim_artist.to_lowercase(),
        cleaned_title.to_lowercase()
    );

    let isrcs: Vec<String> = if let Some(cached_isrcs) = cache.get_isrcs(&isrc_key) {
        cached_isrcs
    } else {
        let query = format!("{prim_artist} {cleaned_title}").trim().to_string();
        let mut search_url = url::Url::parse("https://api.deezer.com/search").ok()?;
        search_url
            .query_pairs_mut()
            .append_pair("q", &query)
            .append_pair("limit", "5");

        let search_json: Value = client
            .http()
            .get(search_url)
            .timeout(SUB_HTTP_TIMEOUT)
            .header("User-Agent", APP_UA)
            .send()
            .await
            .ok()?
            .json()
            .await
            .ok()?;

        let items = search_json.get("data")?.as_array()?;
        let mut ranked: Vec<(u64, u64)> = items
            .iter()
            .filter_map(|it| {
                let id = it.get("id")?.as_u64()?;
                let dur_ms = it.get("duration").and_then(|v| v.as_u64()).map(|s| s * 1000);
                let diff = duration_diff_ms(duration_ms, dur_ms);
                if duration_ms.is_some() && diff > 25_000 {
                    return None;
                }
                Some((diff, id))
            })
            .collect();
        ranked.sort_by_key(|(d, _)| *d);

        let top_ids: Vec<u64> = ranked.into_iter().take(2).map(|(_, id)| id).collect();
        let found: Vec<String> = match top_ids.as_slice() {
            [a, b] => {
                let (ia, ib) = tokio::join!(
                    fetch_deezer_isrc(client, *a),
                    fetch_deezer_isrc(client, *b)
                );
                let mut out = Vec::with_capacity(2);
                if let Some(s) = ia {
                    out.push(s);
                }
                if let Some(s) = ib {
                    if !out.contains(&s) {
                        out.push(s);
                    }
                }
                out
            }
            [a] => fetch_deezer_isrc(client, *a).await.into_iter().collect(),
            _ => vec![],
        };
        cache.put_isrcs(&isrc_key, found.clone());
        found
    };

    for isrc in isrcs {
        // Try TTML and LRC in parallel to halve latency
        let ttml_url = format!("https://lrc.red/s/{isrc}.ttml");
        let lrc_url = format!("https://lrc.red/s/{isrc}.lrc");
        let (ttml_opt, lrc_opt) = tokio::join!(
            async {
                let resp = client
                    .http()
                    .get(&ttml_url)
                    .timeout(SUB_HTTP_TIMEOUT)
                    .header("User-Agent", APP_UA)
                    .send()
                    .await
                    .ok()?;
                if !resp.status().is_success() {
                    return None;
                }
                resp.text().await.ok()
            },
            async {
                let resp = client
                    .http()
                    .get(&lrc_url)
                    .timeout(SUB_HTTP_TIMEOUT)
                    .header("User-Agent", APP_UA)
                    .send()
                    .await
                    .ok()?;
                if !resp.status().is_success() {
                    return None;
                }
                resp.text().await.ok()
            }
        );

        if let Some(xml) = ttml_opt {
            let lines = parse_ttml(&xml);
            if !lines.is_empty() {
                let synced = lines.iter().any(|l| l.time_ms.is_some());
                let word_synced = has_word_sync(&lines);
                return Some(LyricsResult {
                    lines,
                    is_synced: synced,
                    is_word_synced: word_synced,
                    source: "LRC.red • BetterLyrics".to_string(),
                });
            }
        }

        if let Some(lrc_text) = lrc_opt {
            let lines = parse_lrc(&lrc_text);
            if !lines.is_empty() {
                let word_synced = has_word_sync(&lines);
                return Some(LyricsResult {
                    lines,
                    is_synced: true,
                    is_word_synced: word_synced,
                    source: "LRC.red".to_string(),
                });
            }
        }
    }
    None
}

// --- Provider 3: BetterLyrics API (optional custom URL / X-API-Key) ---

async fn try_betterlyrics_api(
    client: &InnerTubeClient,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
    opts: &LyricsQueryOptions,
) -> Option<LyricsResult> {
    let base = opts
        .betterlyrics_api_url
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("https://lyrics-api.boidu.dev/getLyrics");
    let mut u = url::Url::parse(base).ok()?;
    {
        let mut qp = u.query_pairs_mut();
        qp.append_pair("s", &clean_title(title));
        qp.append_pair("a", &primary_artist_name(artist));
        if let Some(ms) = duration_ms {
            qp.append_pair("d", &(ms / 1000).to_string());
        }
    }
    let mut req = client
        .http()
        .get(u)
        .timeout(HTTP_TIMEOUT)
        .header("User-Agent", APP_UA);
    if let Some(key) = opts
        .betterlyrics_api_key
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        req = req.header("X-API-Key", key);
    }
    let resp = req.send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let json: Value = resp.json().await.ok()?;
    if let Some(ttml) = json.get("ttml").and_then(|v| v.as_str()) {
        let lines = parse_ttml(ttml);
        if !lines.is_empty() {
            return Some(LyricsResult {
                is_synced: lines.iter().any(|l| l.time_ms.is_some()),
                is_word_synced: has_word_sync(&lines),
                lines,
                source: "BetterLyrics API".to_string(),
            });
        }
    }
    if let Some(lrc) = json.get("lyrics").and_then(|v| v.as_str()) {
        let lines = parse_lrc(lrc);
        if !lines.is_empty() {
            return Some(LyricsResult {
                is_synced: true,
                is_word_synced: has_word_sync(&lines),
                lines,
                source: "BetterLyrics API".to_string(),
            });
        }
        if !lrc.trim().is_empty() {
            return Some(LyricsResult {
                lines: plain_to_lines(lrc),
                is_synced: false,
                is_word_synced: false,
                source: "BetterLyrics API".to_string(),
            });
        }
    }
    None
}

// --- Provider 4: LRCLIB (Public, synced + enhanced LRC) ---

async fn try_lrclib(
    client: &InnerTubeClient,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
) -> (Option<LyricsResult>, Option<LyricsResult>) {
    let cleaned_title = clean_title(title);
    let prim_artist = primary_artist_name(artist);
    let dur_secs = duration_ms.map(|ms| (ms / 1000) as i64);

    let mut plain_fallback: Option<LyricsResult> = None;

    // 1. Direct exact lookup
    if let Ok(mut u) = url::Url::parse("https://lrclib.net/api/get") {
        {
            let mut qp = u.query_pairs_mut();
            qp.append_pair("artist_name", &prim_artist);
            qp.append_pair("track_name", &cleaned_title);
            if let Some(d) = dur_secs {
                qp.append_pair("duration", &d.to_string());
            }
        }
        if let Ok(resp) = client
            .http()
            .get(u)
            .timeout(HTTP_TIMEOUT)
            .header("User-Agent", APP_UA)
            .send()
            .await
        {
            if resp.status().is_success() {
                if let Ok(json) = resp.json::<Value>().await {
                    if let Some(synced) = json.get("syncedLyrics").and_then(|v| v.as_str()) {
                        let parsed = parse_lrc(synced);
                        if !parsed.is_empty() {
                            return (
                                Some(LyricsResult {
                                    is_word_synced: has_word_sync(&parsed),
                                    lines: parsed,
                                    is_synced: true,
                                    source: "LRCLIB".to_string(),
                                }),
                                plain_fallback,
                            );
                        }
                    }
                    if let Some(plain) = json.get("plainLyrics").and_then(|v| v.as_str()) {
                        if !plain.trim().is_empty() {
                            plain_fallback = Some(LyricsResult {
                                lines: plain_to_lines(plain),
                                is_synced: false,
                                is_word_synced: false,
                                source: "LRCLIB".to_string(),
                            });
                        }
                    }
                }
            }
        }
    }

    // 2. Fuzzy search fallback
    if let Ok(mut u) = url::Url::parse("https://lrclib.net/api/search") {
        let q = if prim_artist.is_empty() {
            cleaned_title.clone()
        } else {
            format!("{prim_artist} {cleaned_title}")
        };
        u.query_pairs_mut().append_pair("q", &q);
        if let Ok(resp) = client
            .http()
            .get(u)
            .timeout(HTTP_TIMEOUT)
            .header("User-Agent", APP_UA)
            .send()
            .await
        {
            if resp.status().is_success() {
                if let Ok(Value::Array(items)) = resp.json::<Value>().await {
                    let mut best_synced: Option<(i64, Vec<LyricLine>)> = None;
                    for it in items {
                        let item_dur = it.get("duration").and_then(|v| v.as_f64()).map(|d| d as i64);
                        let diff = match (dur_secs, item_dur) {
                            (Some(want), Some(got)) => (want - got).abs(),
                            _ => 0,
                        };
                        if dur_secs.is_some() && diff > 15 {
                            continue;
                        }
                        if let Some(synced) = it.get("syncedLyrics").and_then(|v| v.as_str()) {
                            let parsed = parse_lrc(synced);
                            if !parsed.is_empty()
                                && best_synced.as_ref().map(|(bd, _)| diff < *bd).unwrap_or(true)
                            {
                                best_synced = Some((diff, parsed));
                            }
                        } else if plain_fallback.is_none() {
                            if let Some(plain) = it.get("plainLyrics").and_then(|v| v.as_str()) {
                                if !plain.trim().is_empty() {
                                    plain_fallback = Some(LyricsResult {
                                        lines: plain_to_lines(plain),
                                        is_synced: false,
                                        is_word_synced: false,
                                        source: "LRCLIB".to_string(),
                                    });
                                }
                            }
                        }
                    }
                    if let Some((_, lines)) = best_synced {
                        return (
                            Some(LyricsResult {
                                is_word_synced: has_word_sync(&lines),
                                lines,
                                is_synced: true,
                                source: "LRCLIB".to_string(),
                            }),
                            plain_fallback,
                        );
                    }
                }
            }
        }
    }

    (None, plain_fallback)
}

// --- Provider 5: KuGou Music (Public, Base64 LRC) ---

fn encode_uri_component(input: &str) -> String {
    let mut out = String::with_capacity(input.len() + 16);
    for b in input.bytes() {
        if b.is_ascii_alphanumeric() || matches!(b, b'-' | b'_' | b'.' | b'~') {
            out.push(b as char);
        } else {
            out.push_str(&format!("%{b:02X}"));
        }
    }
    out
}

async fn try_kugou(
    client: &InnerTubeClient,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
) -> Option<LyricsResult> {
    let cleaned_title = clean_title(title);
    let prim_artist = primary_artist_name(artist);
    let keyword = format!("{prim_artist} {cleaned_title}").trim().to_string();
    let enc_kw = encode_uri_component(&keyword);

    let search_url = format!(
        "https://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword={enc_kw}&page=1&pagesize=5&showtype=1"
    );

    let search_json: Value = client
        .http()
        .get(&search_url)
        .timeout(SUB_HTTP_TIMEOUT)
        .header("User-Agent", APP_UA)
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;

    let info_list = search_json.pointer("/data/info")?.as_array()?;
    let best = info_list
        .iter()
        .filter_map(|it| {
            let hash = it.get("hash")?.as_str()?;
            let dur_ms = it.get("duration").and_then(|v| v.as_u64()).map(|s| s * 1000);
            let diff = duration_diff_ms(duration_ms, dur_ms);
            if duration_ms.is_some() && diff > 25_000 {
                return None;
            }
            Some((diff, hash.to_string(), dur_ms.unwrap_or(0)))
        })
        .min_by_key(|(d, _, _)| *d)?;

    let dur_param = if best.2 > 0 { best.2 } else { duration_ms.unwrap_or(0) };
    let cand_url = format!(
        "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword={enc_kw}&duration={dur_param}&hash={}",
        encode_uri_component(&best.1)
    );

    let cand_json: Value = client
        .http()
        .get(&cand_url)
        .timeout(SUB_HTTP_TIMEOUT)
        .header("User-Agent", APP_UA)
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;

    let first = cand_json.get("candidates")?.as_array()?.first()?;
    let id_str = first
        .get("id")
        .and_then(|v| {
            v.as_str()
                .map(str::to_string)
                .or_else(|| v.as_u64().map(|n| n.to_string()))
        })?;
    let accesskey = first.get("accesskey")?.as_str()?;

    let mut dl_url = url::Url::parse("https://lyrics.kugou.com/download").ok()?;
    dl_url
        .query_pairs_mut()
        .append_pair("ver", "1")
        .append_pair("client", "pc")
        .append_pair("id", &id_str)
        .append_pair("accesskey", accesskey)
        .append_pair("fmt", "lrc")
        .append_pair("charset", "utf8");

    let dl_json: Value = client
        .http()
        .get(dl_url)
        .timeout(SUB_HTTP_TIMEOUT)
        .header("User-Agent", APP_UA)
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;

    let content_b64 = dl_json.get("content")?.as_str()?;
    let clean_b64: String = content_b64.chars().filter(|c| !c.is_whitespace()).collect();
    let decoded_bytes = BASE64_STD.decode(&clean_b64).ok()?;
    let decoded = String::from_utf8(decoded_bytes).ok()?;
    let lines = parse_lrc(decoded.trim_start_matches('\u{feff}'));
    if lines.is_empty() {
        return None;
    }
    Some(LyricsResult {
        is_word_synced: has_word_sync(&lines),
        lines,
        is_synced: true,
        source: "KuGou".to_string(),
    })
}

// --- Provider 6: NetEase 163 Music (Public, YRC word-synced or LRC) ---

async fn netease_search_best_id(
    client: &InnerTubeClient,
    endpoint: &str,
    keyword: &str,
    duration_ms: Option<u64>,
    dur_key: &str,
) -> Option<u64> {
    let mut search_url = url::Url::parse(endpoint).ok()?;
    search_url
        .query_pairs_mut()
        .append_pair("s", keyword)
        .append_pair("type", "1")
        .append_pair("limit", "5")
        .append_pair("offset", "0");

    let search_json: Value = client
        .http()
        .post(search_url)
        .timeout(SUB_HTTP_TIMEOUT)
        .header("User-Agent", APP_UA)
        .header("Referer", "https://music.163.com/")
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;

    let songs = search_json.pointer("/result/songs")?.as_array()?;
    songs
        .iter()
        .filter_map(|it| {
            let id = it.get("id")?.as_u64()?;
            let dur = it.get(dur_key).and_then(|v| v.as_u64());
            let diff = duration_diff_ms(duration_ms, dur);
            if duration_ms.is_some() && diff > 25_000 {
                return None;
            }
            Some((diff, id))
        })
        .min_by_key(|(d, _)| *d)
        .map(|(_, id)| id)
}

async fn try_netease(
    client: &InnerTubeClient,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
) -> Option<LyricsResult> {
    let cleaned_title = clean_title(title);
    let prim_artist = primary_artist_name(artist);
    let keyword = format!("{prim_artist} {cleaned_title}").trim().to_string();

    let best_id = match netease_search_best_id(
        client,
        "https://music.163.com/api/cloudsearch/pc",
        &keyword,
        duration_ms,
        "dt",
    )
    .await
    {
        Some(id) => id,
        None => {
            netease_search_best_id(
                client,
                "https://music.163.com/api/search/get",
                &keyword,
                duration_ms,
                "duration",
            )
            .await?
        }
    };

    let lyr_url = format!("https://music.163.com/api/song/lyric?id={best_id}&lv=1&yv=1&tv=1");
    let lyr_json: Value = client
        .http()
        .get(&lyr_url)
        .timeout(SUB_HTTP_TIMEOUT)
        .header("User-Agent", APP_UA)
        .header("Referer", "https://music.163.com/")
        .send()
        .await
        .ok()?
        .json()
        .await
        .ok()?;

    if let Some(yrc) = lyr_json.pointer("/yrc/lyric").and_then(|v| v.as_str()) {
        let lines = parse_netease_yrc(yrc);
        if !lines.is_empty() {
            return Some(LyricsResult {
                is_word_synced: has_word_sync(&lines),
                lines,
                is_synced: true,
                source: "NetEase".to_string(),
            });
        }
    }
    if let Some(lrc) = lyr_json.pointer("/lrc/lyric").and_then(|v| v.as_str()) {
        let lines = parse_lrc(lrc);
        if !lines.is_empty() {
            return Some(LyricsResult {
                is_word_synced: has_word_sync(&lines),
                lines,
                is_synced: true,
                source: "NetEase".to_string(),
            });
        }
    }
    None
}

// --- Provider 7: SimpMusic Lyrics (optional self-hosted base URL) ---

fn parse_simpmusic_item(item: &Value) -> Option<LyricsResult> {
    if let Some(synced) = item
        .get("syncedLyrics")
        .or_else(|| item.get("richSyncLyrics"))
        .and_then(|v| v.as_str())
    {
        let lines = parse_lrc(synced);
        if !lines.is_empty() {
            return Some(LyricsResult {
                is_word_synced: has_word_sync(&lines),
                lines,
                is_synced: true,
                source: "SimpMusic".to_string(),
            });
        }
    }
    if let Some(plain) = item.get("plainLyrics").and_then(|v| v.as_str()) {
        if !plain.trim().is_empty() {
            return Some(LyricsResult {
                lines: plain_to_lines(plain),
                is_synced: false,
                is_word_synced: false,
                source: "SimpMusic".to_string(),
            });
        }
    }
    None
}

async fn try_simpmusic(
    client: &InnerTubeClient,
    video_id: &str,
    title: &str,
    artist: &str,
    opts: &LyricsQueryOptions,
) -> Option<LyricsResult> {
    let base = opts
        .simpmusic_api_url
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("https://api-lyrics.simpmusic.org")
        .trim_end_matches('/');

    let v1_url = format!("{base}/v1/{video_id}");
    if let Ok(resp) = client
        .http()
        .get(&v1_url)
        .timeout(HTTP_TIMEOUT)
        .header("User-Agent", APP_UA)
        .send()
        .await
    {
        if resp.status().is_success() {
            if let Ok(json) = resp.json::<Value>().await {
                if let Some(arr) = json.get("data").and_then(|v| v.as_array()) {
                    if let Some(res) = arr.iter().find_map(parse_simpmusic_item) {
                        return Some(res);
                    }
                }
                if let Some(res) = parse_simpmusic_item(&json) {
                    return Some(res);
                }
            }
        }
    }

    let q = format!("{} {}", primary_artist_name(artist), clean_title(title));
    if let Ok(mut search_url) = url::Url::parse(&format!("{base}/v1/search")) {
        search_url.query_pairs_mut().append_pair("q", q.trim());
        if let Ok(resp) = client
            .http()
            .get(search_url)
            .timeout(HTTP_TIMEOUT)
            .header("User-Agent", APP_UA)
            .send()
            .await
        {
            if resp.status().is_success() {
                if let Ok(json) = resp.json::<Value>().await {
                    if let Some(arr) = json
                        .get("data")
                        .and_then(|v| v.as_array())
                        .or_else(|| json.as_array())
                    {
                        if let Some(res) = arr.iter().find_map(parse_simpmusic_item) {
                            return Some(res);
                        }
                    }
                }
            }
        }
    }
    None
}

// --- Provider 8: PaxSenix Extended (Spotify / Musixmatch via Bearer API key) ---

fn parse_paxsenix_generic(json: &Value, label: &str) -> Option<LyricsResult> {
    let apple_lines = parse_paxsenix_apple_json(json);
    if !apple_lines.is_empty() {
        return Some(LyricsResult {
            is_synced: apple_lines.iter().any(|l| l.time_ms.is_some()),
            is_word_synced: has_word_sync(&apple_lines),
            lines: apple_lines,
            source: label.to_string(),
        });
    }
    if let Some(lrc) = json
        .get("lrc")
        .or_else(|| json.get("syncedLyrics"))
        .and_then(|v| v.as_str())
    {
        let lines = parse_lrc(lrc);
        if !lines.is_empty() {
            return Some(LyricsResult {
                is_word_synced: has_word_sync(&lines),
                lines,
                is_synced: true,
                source: label.to_string(),
            });
        }
    }
    if let Some(plain) = json
        .get("plain")
        .or_else(|| json.get("lyrics"))
        .and_then(|v| v.as_str())
    {
        if !plain.trim().is_empty() {
            return Some(LyricsResult {
                lines: plain_to_lines(plain),
                is_synced: false,
                is_word_synced: false,
                source: label.to_string(),
            });
        }
    }
    None
}

async fn try_paxsenix_ext(
    client: &InnerTubeClient,
    title: &str,
    artist: &str,
    opts: &LyricsQueryOptions,
) -> Option<LyricsResult> {
    let api_key = opts
        .paxsenix_api_key
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())?;
    let auth_header = format!("Bearer {api_key}");
    let q = format!("{} {}", primary_artist_name(artist), clean_title(title));

    for (slug, label) in [
        ("spotify", "PaxSenix • Spotify"),
        ("musixmatch", "PaxSenix • Musixmatch"),
    ] {
        let Ok(mut search_url) =
            url::Url::parse(&format!("https://lyrics.paxsenix.org/{slug}/search"))
        else {
            continue;
        };
        search_url.query_pairs_mut().append_pair("q", q.trim());
        let Ok(sresp) = client
            .http()
            .get(search_url)
            .timeout(HTTP_TIMEOUT)
            .header("User-Agent", APP_UA)
            .header("Authorization", &auth_header)
            .send()
            .await
        else {
            continue;
        };
        if !sresp.status().is_success() {
            continue;
        }
        let Ok(sjson) = sresp.json::<Value>().await else {
            continue;
        };
        let id_opt = sjson
            .as_array()
            .and_then(|a| a.first())
            .or_else(|| sjson.get("results").and_then(|v| v.as_array()).and_then(|a| a.first()))
            .and_then(|it| {
                it.get("id")
                    .and_then(|v| v.as_str().map(|s| s.to_string()))
                    .or_else(|| it.get("trackId").and_then(|v| v.as_str().map(|s| s.to_string())))
            });
        let Some(track_id) = id_opt else {
            continue;
        };
        let lyr_url = format!("https://lyrics.paxsenix.org/{slug}/lyrics?id={track_id}");
        let Ok(lresp) = client
            .http()
            .get(&lyr_url)
            .timeout(HTTP_TIMEOUT)
            .header("User-Agent", APP_UA)
            .header("Authorization", &auth_header)
            .send()
            .await
        else {
            continue;
        };
        if !lresp.status().is_success() {
            continue;
        }
        if let Ok(ljson) = lresp.json::<Value>().await {
            if let Some(res) = parse_paxsenix_generic(&ljson, label) {
                return Some(res);
            }
        }
    }
    None
}

// --- Provider 9: YouTube Music official lyrics ---

async fn try_ytm_lyrics(client: &InnerTubeClient, video_id: &str) -> Option<LyricsResult> {
    let next_json = client.next_radio(video_id, None).await.ok()?;
    let tabs = next_json
        .pointer("/contents/singleColumnMusicWatchNextResultsRenderer/tabbedRenderer/watchNextTabbedResultsRenderer/tabs")
        .and_then(|v| v.as_array())?;

    let lyrics_bid = tabs.iter().find_map(|t| {
        let bid = t
            .pointer("/tabRenderer/endpoint/browseEndpoint/browseId")
            .and_then(|v| v.as_str())?;
        if bid.starts_with("MPLYt_") {
            Some(bid.to_string())
        } else {
            None
        }
    })?;

    let lyr_json = client.browse(Some(&lyrics_bid), None).await.ok()?;
    let md = lyr_json
        .pointer("/contents/sectionListRenderer/contents/0/musicDescriptionShelfRenderer")?;
    let text = md.get("description").map(join_runs)?;
    if text.trim().is_empty() {
        return None;
    }
    let footer = md
        .get("footer")
        .map(join_runs)
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(|| "YouTube Music".to_string());

    Some(LyricsResult {
        lines: plain_to_lines(&text),
        is_synced: false,
        is_word_synced: false,
        source: footer,
    })
}

pub async fn fetch_lyrics(
    client: &InnerTubeClient,
    cache: &LyricsCache,
    video_id: &str,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
) -> Result<LyricsResult, YtMusicError> {
    fetch_lyrics_with_options(
        client,
        cache,
        video_id,
        title,
        artist,
        duration_ms,
        &default_lyrics_options(),
    )
    .await
}

pub async fn fetch_lyrics_with_options(
    client: &InnerTubeClient,
    cache: &LyricsCache,
    video_id: &str,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
    opts: &LyricsQueryOptions,
) -> Result<LyricsResult, YtMusicError> {
    let effective_opts = if opts.enabled_providers.is_empty() {
        default_lyrics_options()
    } else {
        opts.clone()
    };
    let sig = options_signature(&effective_opts);
    if effective_opts.enabled_providers.len() != 1 {
        if let Some(manual) = cache.get_manual(video_id) {
            return Ok(manual);
        }
    }
    if let Some(cached) = cache.get(video_id, &sig) {
        return Ok(cached);
    }

    let probe_key = LyricsCache::probe_key(video_id, title, artist);
    let mut plain_fallback: Option<LyricsResult> = None;

    for provider in &effective_opts.enabled_providers {
        let candidate: Option<LyricsResult> =
            if let Some(cached_probe) = cache.get_provider_probe(&probe_key, provider) {
                cached_probe
            } else {
                let fetched = match provider.as_str() {
                    "paxsenix_apple" => try_paxsenix_apple(client, title, artist, duration_ms).await,
                    "lrcred" => try_lrcred(client, cache, title, artist, duration_ms).await,
                    "betterlyrics_api" => {
                        try_betterlyrics_api(client, title, artist, duration_ms, &effective_opts)
                            .await
                    }
                    "lrclib" => {
                        let (synced, plain) = try_lrclib(client, title, artist, duration_ms).await;
                        synced.or(plain)
                    }
                    "kugou" => try_kugou(client, title, artist, duration_ms).await,
                    "netease" => try_netease(client, title, artist, duration_ms).await,
                    "simpmusic" => {
                        try_simpmusic(client, video_id, title, artist, &effective_opts).await
                    }
                    "paxsenix_ext" => {
                        try_paxsenix_ext(client, title, artist, &effective_opts).await
                    }
                    "ytmusic" => try_ytm_lyrics(client, video_id).await,
                    _ => None,
                };
                cache.put_provider_probe(&probe_key, provider, fetched.clone());
                if let Some(ref found_res) = fetched {
                    if !video_id.is_empty() {
                        let single_opts = LyricsQueryOptions {
                            enabled_providers: vec![provider.clone()],
                            paxsenix_api_key: effective_opts.paxsenix_api_key.clone(),
                            betterlyrics_api_url: effective_opts.betterlyrics_api_url.clone(),
                            betterlyrics_api_key: effective_opts.betterlyrics_api_key.clone(),
                            simpmusic_api_url: effective_opts.simpmusic_api_url.clone(),
                        };
                        cache.put(video_id, &options_signature(&single_opts), found_res.clone());
                    }
                }
                fetched
            };

        if let Some(res) = candidate {
            if res.is_synced {
                cache.put(video_id, &sig, res.clone());
                return Ok(res);
            } else if plain_fallback.is_none() {
                plain_fallback = Some(res);
            }
        }
    }

    if let Some(plain) = plain_fallback {
        cache.put(video_id, &sig, plain.clone());
        return Ok(plain);
    }

    Err(YtMusicError::NotFound("Letra no disponible".to_string()))
}

fn provider_requires_missing_config(provider_id: &str, opts: &LyricsQueryOptions) -> bool {
    match provider_id {
        "betterlyrics_api" => {
            let has_url = opts
                .betterlyrics_api_url
                .as_deref()
                .map(|s| !s.trim().is_empty())
                .unwrap_or(false);
            let has_key = opts
                .betterlyrics_api_key
                .as_deref()
                .map(|s| !s.trim().is_empty())
                .unwrap_or(false);
            !has_url && !has_key
        }
        "simpmusic" => !opts
            .simpmusic_api_url
            .as_deref()
            .map(|s| !s.trim().is_empty())
            .unwrap_or(false),
        "paxsenix_ext" => !opts
            .paxsenix_api_key
            .as_deref()
            .map(|s| !s.trim().is_empty())
            .unwrap_or(false),
        _ => false,
    }
}

#[allow(clippy::too_many_arguments)]
pub async fn probe_single_lyrics_provider(
    client: &InnerTubeClient,
    cache: &LyricsCache,
    video_id: &str,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
    provider_id: &str,
    opts: &LyricsQueryOptions,
) -> LyricsProviderCandidate {
    let requires_config = provider_requires_missing_config(provider_id, opts);
    if requires_config {
        return LyricsProviderCandidate {
            provider_id: provider_id.to_string(),
            provider_name: provider_display_name(provider_id).to_string(),
            found: false,
            requires_config: true,
            error_reason: Some("Requiere configurar API/URL".to_string()),
            result: None,
        };
    }

    if provider_id == "ytmusic" && video_id.trim().is_empty() {
        return LyricsProviderCandidate {
            provider_id: provider_id.to_string(),
            provider_name: provider_display_name(provider_id).to_string(),
            found: false,
            requires_config: false,
            error_reason: Some("Sin resultado".to_string()),
            result: None,
        };
    }

    let probe_key = LyricsCache::probe_key(video_id, title, artist);
    let res = if let Some(cached) = cache.get_provider_probe(&probe_key, provider_id) {
        cached
    } else {
        let fut = async {
            match provider_id {
                "paxsenix_apple" => try_paxsenix_apple(client, title, artist, duration_ms).await,
                "lrcred" => try_lrcred(client, cache, title, artist, duration_ms).await,
                "lrclib" => {
                    let (s, p) = try_lrclib(client, title, artist, duration_ms).await;
                    s.or(p)
                }
                "kugou" => try_kugou(client, title, artist, duration_ms).await,
                "netease" => try_netease(client, title, artist, duration_ms).await,
                "ytmusic" => try_ytm_lyrics(client, video_id).await,
                "betterlyrics_api" => {
                    try_betterlyrics_api(client, title, artist, duration_ms, opts).await
                }
                "simpmusic" => try_simpmusic(client, video_id, title, artist, opts).await,
                "paxsenix_ext" => try_paxsenix_ext(client, title, artist, opts).await,
                _ => None,
            }
        };
        match tokio::time::timeout(PROBE_PROVIDER_TIMEOUT, fut).await {
            Ok(fetched) => {
                cache.put_provider_probe(&probe_key, provider_id, fetched.clone());
                if let Some(ref found_res) = fetched {
                    if !video_id.is_empty() {
                        let single_opts = LyricsQueryOptions {
                            enabled_providers: vec![provider_id.to_string()],
                            paxsenix_api_key: opts.paxsenix_api_key.clone(),
                            betterlyrics_api_url: opts.betterlyrics_api_url.clone(),
                            betterlyrics_api_key: opts.betterlyrics_api_key.clone(),
                            simpmusic_api_url: opts.simpmusic_api_url.clone(),
                        };
                        cache.put(video_id, &options_signature(&single_opts), found_res.clone());
                    }
                }
                fetched
            }
            Err(_) => None,
        }
    };

    let found = res.is_some();
    LyricsProviderCandidate {
        provider_id: provider_id.to_string(),
        provider_name: provider_display_name(provider_id).to_string(),
        found,
        requires_config: false,
        error_reason: if found {
            None
        } else {
            Some("Sin resultado".to_string())
        },
        result: res,
    }
}

pub async fn probe_all_lyrics_providers(
    client: &InnerTubeClient,
    cache: &LyricsCache,
    video_id: &str,
    title: &str,
    artist: &str,
    duration_ms: Option<u64>,
    opts: &LyricsQueryOptions,
) -> Vec<LyricsProviderCandidate> {
    let (c_pxa, c_lrcr, c_lrclib, c_kugou, c_netease, c_ytm, c_bl, c_sm, c_pxe) = tokio::join!(
        probe_single_lyrics_provider(client, cache, video_id, title, artist, duration_ms, "paxsenix_apple", opts),
        probe_single_lyrics_provider(client, cache, video_id, title, artist, duration_ms, "lrcred", opts),
        probe_single_lyrics_provider(client, cache, video_id, title, artist, duration_ms, "lrclib", opts),
        probe_single_lyrics_provider(client, cache, video_id, title, artist, duration_ms, "kugou", opts),
        probe_single_lyrics_provider(client, cache, video_id, title, artist, duration_ms, "netease", opts),
        probe_single_lyrics_provider(client, cache, video_id, title, artist, duration_ms, "ytmusic", opts),
        probe_single_lyrics_provider(client, cache, video_id, title, artist, duration_ms, "betterlyrics_api", opts),
        probe_single_lyrics_provider(client, cache, video_id, title, artist, duration_ms, "simpmusic", opts),
        probe_single_lyrics_provider(client, cache, video_id, title, artist, duration_ms, "paxsenix_ext", opts),
    );

    let mut by_id: HashMap<&str, LyricsProviderCandidate> = HashMap::new();
    for cand in [c_pxa, c_lrcr, c_lrclib, c_kugou, c_netease, c_ytm, c_bl, c_sm, c_pxe] {
        by_id.insert(
            match cand.provider_id.as_str() {
                "paxsenix_apple" => "paxsenix_apple",
                "lrcred" => "lrcred",
                "lrclib" => "lrclib",
                "kugou" => "kugou",
                "netease" => "netease",
                "ytmusic" => "ytmusic",
                "betterlyrics_api" => "betterlyrics_api",
                "simpmusic" => "simpmusic",
                "paxsenix_ext" => "paxsenix_ext",
                _ => continue,
            },
            cand,
        );
    }

    let mut ordered_ids: Vec<String> = Vec::new();
    for id in &opts.enabled_providers {
        if !ordered_ids.contains(id) {
            ordered_ids.push(id.clone());
        }
    }
    for &id in DEFAULT_PROVIDER_ORDER {
        if !ordered_ids.iter().any(|x| x == id) {
            ordered_ids.push(id.to_string());
        }
    }

    let mut out = Vec::with_capacity(ordered_ids.len());
    for id in ordered_ids {
        if let Some(cand) = by_id.remove(id.as_str()) {
            out.push(cand);
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_clean_title() {
        assert_eq!(
            clean_title("Instant Crush (feat. Julian Casablancas)"),
            "Instant Crush"
        );
        assert_eq!(
            clean_title("Get Lucky (Official Audio) [Remastered 2023]"),
            "Get Lucky"
        );
        assert_eq!(
            clean_title("Blinding Lights (Official Video)"),
            "Blinding Lights"
        );
        assert_eq!(clean_title("Normal Song (Part 2)"), "Normal Song (Part 2)");
    }

    #[test]
    fn test_parse_lrc_and_enhanced() {
        let lrc = "\
[ti:Test]
[ar:Artist]
[00:26.31] First line
[00:30.70] <00:30.70>Second <00:31.20>line
[00:10.00][00:45.500] Chorus line
[00:35.00]
";
        let lines = parse_lrc(lrc);
        assert_eq!(lines.len(), 4);
        assert_eq!(lines[0].time_ms, Some(10_000));
        assert_eq!(lines[0].text, "Chorus line");
        assert_eq!(lines[1].time_ms, Some(26_310));
        assert_eq!(lines[1].text, "First line");
        assert_eq!(lines[2].time_ms, Some(30_700));
        assert_eq!(lines[2].text, "Second line");
        assert_eq!(lines[2].words.len(), 2);
        assert_eq!(lines[2].words[0].start_ms, 30_700);
        assert_eq!(lines[2].words[1].start_ms, 31_200);
        assert_eq!(lines[3].time_ms, Some(45_500));
    }

    #[test]
    fn test_parse_paxsenix_apple_json() {
        let sample = serde_json::json!({
            "content": [
                {
                    "timestamp": 1000,
                    "endtime": 2500,
                    "text": [
                        { "text": "Hel", "timestamp": 1000, "endtime": 1300, "part": true },
                        { "text": "lo", "timestamp": 1300, "endtime": 1700, "part": false },
                        { "text": "world", "timestamp": 1800, "endtime": 2500, "part": false }
                    ]
                }
            ]
        });
        let lines = parse_paxsenix_apple_json(&sample);
        assert_eq!(lines.len(), 1);
        assert_eq!(lines[0].text, "Hello world");
        assert_eq!(lines[0].time_ms, Some(1000));
        assert_eq!(lines[0].end_ms, Some(2500));
        assert_eq!(lines[0].words.len(), 3);
        assert!(lines[0].words[0].is_part);
        assert!(!lines[0].words[2].is_part);
    }

    #[test]
    fn test_parse_ttml() {
        let xml = r#"
<tt xmlns="http://www.w3.org/ns/ttml">
  <body><div>
    <p begin="00:05.500" end="00:08.000"><span begin="00:05.500" end="00:06.100">I&apos;m</span> <span begin="00:06.200" end="00:07.000">feel</span><span begin="00:07.000" end="00:08.000">ing</span></p>
    <p begin="01:02.000" end="01:05.000">Simple &amp; clear</p>
  </div></body>
</tt>"#;
        let lines = parse_ttml(xml);
        assert_eq!(lines.len(), 2);
        assert_eq!(lines[0].time_ms, Some(5_500));
        assert_eq!(lines[0].end_ms, Some(8_000));
        assert_eq!(lines[0].text, "I'm feeling");
        assert_eq!(lines[0].words.len(), 3);
        assert_eq!(lines[1].time_ms, Some(62_000));
        assert_eq!(lines[1].text, "Simple & clear");
    }

    #[test]
    fn test_parse_netease_yrc() {
        let yrc = "[12000,3000](12000,500,0)Hel(12500,500,0)lo (13000,1000,0)world\n";
        let lines = parse_netease_yrc(yrc);
        assert_eq!(lines.len(), 1);
        assert_eq!(lines[0].time_ms, Some(12_000));
        assert_eq!(lines[0].end_ms, Some(15_000));
        assert_eq!(lines[0].text, "Hello world");
        assert_eq!(lines[0].words.len(), 3);
        assert_eq!(lines[0].words[2].start_ms, 13_000);
        assert_eq!(lines[0].words[2].end_ms, 14_000);
    }
}
