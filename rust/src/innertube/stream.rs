use crate::innertube::clients::{
    android_vr_context, ios_context, ios_producer_context, ANDROID_VR_UA, IOS_PRODUCER_UA, IOS_UA,
    YOUTUBE_BASE,
};
use crate::innertube::InnerTubeClient;
use crate::models::{StreamInfo, YtMusicError};
use parking_lot::RwLock;
use serde_json::{json, Value};
use std::collections::HashMap;
use std::time::{SystemTime, UNIX_EPOCH};

const DEFAULT_TTL_SECS: u64 = 18_000; // 5 hours
const REFRESH_SAFETY_MARGIN_SECS: u64 = 300; // 5 minutes

pub struct StreamCache {
    entries: RwLock<HashMap<String, StreamInfo>>,
}

impl StreamCache {
    pub fn new() -> Self {
        Self {
            entries: RwLock::new(HashMap::new()),
        }
    }

    pub fn get(&self, video_id: &str) -> Option<StreamInfo> {
        let now = now_epoch_sec();
        let map = self.entries.read();
        let info = map.get(video_id)?;
        if now + REFRESH_SAFETY_MARGIN_SECS < info.expires_at_epoch_sec {
            Some(info.clone())
        } else {
            None
        }
    }

    pub fn put(&self, info: StreamInfo) {
        self.entries.write().insert(info.video_id.clone(), info);
    }

    pub fn invalidate(&self, video_id: &str) {
        self.entries.write().remove(video_id);
    }
}

impl Default for StreamCache {
    fn default() -> Self {
        Self::new()
    }
}

fn now_epoch_sec() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}

fn extract_expire_epoch(url: &str) -> u64 {
    if let Ok(parsed) = url::Url::parse(url) {
        for (k, v) in parsed.query_pairs() {
            if k == "expire" {
                if let Ok(ts) = v.parse::<u64>() {
                    return ts;
                }
            }
        }
    }
    now_epoch_sec() + DEFAULT_TTL_SECS
}

fn pick_best_audio(json: &Value, video_id: &str, user_agent: &str, client_name: &str) -> Option<StreamInfo> {
    let status = json.pointer("/playabilityStatus/status").and_then(|v| v.as_str())?;
    if status != "OK" {
        return None;
    }

    let formats = json
        .pointer("/streamingData/adaptiveFormats")
        .and_then(|v| v.as_array())?;

    let mut best: Option<(u8, u64, &Value)> = None;
    for fmt in formats {
        let mime = match fmt.get("mimeType").and_then(|v| v.as_str()) {
            Some(m) => m,
            None => continue,
        };
        if !mime.starts_with("audio/") {
            continue;
        }
        let Some(url) = fmt.get("url").and_then(|v| v.as_str()) else {
            continue;
        };
        if url.is_empty() {
            continue;
        }
        let bitrate = fmt.get("bitrate").and_then(|v| v.as_u64()).unwrap_or(0);
        // Prefer standard high-quality Opus (251) / AAC (140) with Android ExoPlayer support
        let codec_rank: u8 = if mime.contains("audio/webm") && mime.contains("opus") {
            3
        } else if mime.contains("audio/mp4") && mime.contains("mp4a") {
            2
        } else {
            1
        };
        let score = (codec_rank, bitrate);
        match best {
            None => best = Some((score.0, score.1, fmt)),
            Some((b_rank, b_br, _)) => {
                // Compare bitrate strongly, break ties / close bitrates by codec rank
                if bitrate > b_br + 15_000 || (bitrate + 15_000 >= b_br && codec_rank > b_rank && bitrate >= 96_000) {
                    best = Some((score.0, score.1, fmt));
                }
            }
        }
    }

    let (_, bitrate, chosen) = best?;
    let url = chosen.get("url")?.as_str()?.to_string();
    let mime_type = chosen
        .get("mimeType")
        .and_then(|v| v.as_str())
        .unwrap_or("audio/webm")
        .to_string();
    let duration_ms = chosen
        .get("approxDurationMs")
        .and_then(|v| v.as_str())
        .and_then(|s| s.parse::<u64>().ok())
        .or_else(|| chosen.get("approxDurationMs").and_then(|v| v.as_u64()));
    let content_length = chosen
        .get("contentLength")
        .and_then(|v| v.as_str())
        .and_then(|s| s.parse::<u64>().ok())
        .or_else(|| chosen.get("contentLength").and_then(|v| v.as_u64()));
    let playback_url = json
        .pointer("/playbackTracking/videostatsPlaybackUrl/baseUrl")
        .and_then(|v| v.as_str())
        .map(|s| s.to_string());
    let watchtime_url = json
        .pointer("/playbackTracking/videostatsWatchtimeUrl/baseUrl")
        .and_then(|v| v.as_str())
        .map(|s| s.to_string());
    let expires_at_epoch_sec = extract_expire_epoch(&url);

    Some(StreamInfo {
        video_id: video_id.to_string(),
        url,
        user_agent: user_agent.to_string(),
        mime_type,
        bitrate,
        duration_ms,
        content_length,
        expires_at_epoch_sec,
        client_used: client_name.to_string(),
        playback_url,
        watchtime_url,
    })
}

async fn fetch_player(
    client: &InnerTubeClient,
    context: Value,
    user_agent: &str,
    video_id: &str,
    visitor_data: Option<&str>,
) -> Result<Value, YtMusicError> {
    let url = format!("{YOUTUBE_BASE}/youtubei/v1/player?prettyPrint=false");
    let body = json!({
        "context": context,
        "videoId": video_id,
        "contentCheckOk": true,
        "racyCheckOk": true,
    });
    let mut req = client
        .http()
        .post(&url)
        .header("User-Agent", user_agent)
        .json(&body);
    if let Some(vd) = visitor_data {
        req = req.header("X-Goog-Visitor-Id", vd);
    }
    let resp = req
        .send()
        .await
        .map_err(|e| YtMusicError::Network(format!("Player request failed: {e}")))?;
    let status = resp.status();
    let text = resp
        .text()
        .await
        .map_err(|e| YtMusicError::Network(format!("Player read failed: {e}")))?;
    if !status.is_success() {
        return Err(YtMusicError::Api(format!("Player HTTP {status}")));
    }
    let json: Value = serde_json::from_str(&text)
        .map_err(|e| YtMusicError::Parse(format!("Invalid player JSON: {e}")))?;
    // Keep signed-in WEB_REMIX visitorData isolated from unauthenticated mobile player calls
    if !client.is_signed_in() {
        client.update_visitor_data_from(&json);
    }
    Ok(json)
}

pub async fn resolve_audio_stream(
    client: &InnerTubeClient,
    cache: &StreamCache,
    video_id: &str,
) -> Result<StreamInfo, YtMusicError> {
    if let Some(cached) = cache.get(video_id) {
        return Ok(cached);
    }

    let mut errors = Vec::new();

    // 1. Primary: IOS_PRODUCER (no GVS PoToken cutoff, full HTTP 206 seeking)
    match fetch_player(
        client,
        ios_producer_context(client.hl(), client.gl()),
        IOS_PRODUCER_UA,
        video_id,
        None,
    )
    .await
    {
        Ok(json) => {
            if let Some(info) = pick_best_audio(&json, video_id, IOS_PRODUCER_UA, "IOS_PRODUCER") {
                cache.put(info.clone());
                return Ok(info);
            }
            let reason = json
                .pointer("/playabilityStatus/reason")
                .and_then(|v| v.as_str())
                .unwrap_or("no direct audio formats");
            errors.push(format!("IOS_PRODUCER: {reason}"));
        }
        Err(e) => errors.push(format!("IOS_PRODUCER: {e}")),
    }

    // 2. Fallback 1: IOS client
    match fetch_player(
        client,
        ios_context(client.hl(), client.gl(), None),
        IOS_UA,
        video_id,
        None,
    )
    .await
    {
        Ok(json) => {
            if let Some(info) = pick_best_audio(&json, video_id, IOS_UA, "IOS") {
                cache.put(info.clone());
                return Ok(info);
            }
            let reason = json
                .pointer("/playabilityStatus/reason")
                .and_then(|v| v.as_str())
                .unwrap_or("no direct audio formats");
            errors.push(format!("IOS: {reason}"));
        }
        Err(e) => errors.push(format!("IOS: {e}")),
    }

    // 3. Fallback 2: ANDROID_VR client
    match fetch_player(
        client,
        android_vr_context(client.hl(), client.gl(), None),
        ANDROID_VR_UA,
        video_id,
        None,
    )
    .await
    {
        Ok(json) => {
            if let Some(info) = pick_best_audio(&json, video_id, ANDROID_VR_UA, "ANDROID_VR") {
                cache.put(info.clone());
                return Ok(info);
            }
            let reason = json
                .pointer("/playabilityStatus/reason")
                .and_then(|v| v.as_str())
                .unwrap_or("no direct audio formats");
            errors.push(format!("ANDROID_VR: {reason}"));
        }
        Err(e) => errors.push(format!("ANDROID_VR: {e}")),
    }

    Err(YtMusicError::StreamUnavailable(format!(
        "Could not resolve playable audio for {video_id} ({})",
        errors.join("; ")
    )))
}

pub async fn resolve_audio_stream_fallback(
    client: &InnerTubeClient,
    cache: &StreamCache,
    video_id: &str,
) -> Result<StreamInfo, YtMusicError> {
    let prev_client = cache.get(video_id).map(|s| s.client_used);
    let mut errors = Vec::new();

    if prev_client.as_deref() != Some("IOS") {
        match fetch_player(
            client,
            ios_context(client.hl(), client.gl(), None),
            IOS_UA,
            video_id,
            None,
        )
        .await
        {
            Ok(json) => {
                if let Some(info) = pick_best_audio(&json, video_id, IOS_UA, "IOS") {
                    cache.put(info.clone());
                    return Ok(info);
                }
                let reason = json
                    .pointer("/playabilityStatus/reason")
                    .and_then(|v| v.as_str())
                    .unwrap_or("no direct audio formats");
                errors.push(format!("IOS: {reason}"));
            }
            Err(e) => errors.push(format!("IOS: {e}")),
        }
    }

    match fetch_player(
        client,
        android_vr_context(client.hl(), client.gl(), None),
        ANDROID_VR_UA,
        video_id,
        None,
    )
    .await
    {
        Ok(json) => {
            if let Some(info) = pick_best_audio(&json, video_id, ANDROID_VR_UA, "ANDROID_VR") {
                cache.put(info.clone());
                return Ok(info);
            }
            let reason = json
                .pointer("/playabilityStatus/reason")
                .and_then(|v| v.as_str())
                .unwrap_or("no direct audio formats");
            errors.push(format!("ANDROID_VR: {reason}"));
        }
        Err(e) => errors.push(format!("ANDROID_VR: {e}")),
    }

    Err(YtMusicError::StreamUnavailable(format!(
        "Fallback unavailable for {video_id}: {}",
        errors.join("; ")
    )))
}

pub async fn fetch_stream_chunk(
    client: &InnerTubeClient,
    url: &str,
    user_agent: &str,
    start: u64,
    end: u64,
) -> Result<Vec<u8>, YtMusicError> {
    let range_header = format!("bytes={start}-{end}");
    let resp = client
        .http()
        .get(url)
        .header("User-Agent", user_agent)
        .header("Range", &range_header)
        .send()
        .await
        .map_err(|e| YtMusicError::Network(format!("Chunk fetch failed: {e}")))?;

    let status = resp.status();
    if status.as_u16() != 206 && status.as_u16() != 200 {
        return Err(YtMusicError::Api(format!(
            "Chunk fetch HTTP {status} for range {range_header}"
        )));
    }
    let bytes = resp
        .bytes()
        .await
        .map_err(|e| YtMusicError::Network(format!("Chunk read failed: {e}")))?;
    Ok(bytes.to_vec())
}
