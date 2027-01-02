pub mod artwork;
pub mod auth;
pub mod clients;
pub mod lyrics;
pub mod parser;
pub mod stream;

use crate::innertube::auth::{apply_web_remix_auth, AuthSession};
use crate::innertube::clients::{
    search_filter_params, web_remix_context, WEB_REMIX_ORIGIN, WEB_REMIX_UA,
};
use crate::models::{SearchFilter, YtMusicError};
use parking_lot::RwLock;
use reqwest::Client;
use serde_json::{json, Value};
use std::time::Duration;

pub struct InnerTubeClient {
    http: Client,
    hl: String,
    gl: String,
    visitor_data: RwLock<Option<String>>,
    auth: RwLock<Option<AuthSession>>,
}

impl InnerTubeClient {
    pub fn new(hl: String, gl: String) -> Result<Self, YtMusicError> {
        let http = Client::builder()
            .timeout(Duration::from_secs(20))
            .connect_timeout(Duration::from_secs(10))
            .gzip(true)
            .deflate(true)
            .build()
            .map_err(|e| YtMusicError::Network(format!("HTTP client init failed: {e}")))?;
        Ok(Self {
            http,
            hl: if hl.trim().is_empty() {
                "es".to_string()
            } else {
                hl
            },
            gl: if gl.trim().is_empty() {
                "US".to_string()
            } else {
                gl
            },
            visitor_data: RwLock::new(None),
            auth: RwLock::new(None),
        })
    }

    pub fn set_auth(&self, session: Option<AuthSession>) {
        if let Some(ref s) = session {
            if let Some(ref vd) = s.visitor_data {
                if !vd.is_empty() {
                    *self.visitor_data.write() = Some(vd.clone());
                }
            }
        }
        *self.auth.write() = session;
    }

    pub fn get_auth(&self) -> Option<AuthSession> {
        self.auth.read().clone()
    }

    pub fn is_signed_in(&self) -> bool {
        self.auth.read().is_some()
    }

    pub fn http(&self) -> &Client {
        &self.http
    }

    pub fn hl(&self) -> &str {
        &self.hl
    }

    pub fn gl(&self) -> &str {
        &self.gl
    }

    pub fn visitor_data(&self) -> Option<String> {
        self.visitor_data.read().clone()
    }

    pub fn update_visitor_data_from(&self, json: &Value) {
        if let Some(vd) = json
            .pointer("/responseContext/visitorData")
            .and_then(|v| v.as_str())
        {
            if !vd.is_empty() {
                *self.visitor_data.write() = Some(vd.to_string());
            }
        }
    }

    async fn post_web_remix(
        &self,
        endpoint: &str,
        body: Value,
        continuation: Option<&str>,
    ) -> Result<Value, YtMusicError> {
        let mut url = format!("{WEB_REMIX_ORIGIN}/youtubei/v1/{endpoint}?prettyPrint=false");
        if let Some(ctoken) = continuation {
            if !ctoken.is_empty() {
                let encoded: String = url::form_urlencoded::byte_serialize(ctoken.as_bytes()).collect();
                url.push_str(&format!("&ctoken={encoded}&continuation={encoded}&type=next"));
            }
        }

        let mut req = self
            .http
            .post(&url)
            .header("Origin", WEB_REMIX_ORIGIN)
            .header("Referer", format!("{WEB_REMIX_ORIGIN}/"))
            .header("User-Agent", WEB_REMIX_UA)
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", "1.20261213.16.00")
            .json(&body);

        if let Some(vd) = self.visitor_data() {
            req = req.header("X-Goog-Visitor-Id", vd);
        }

        if let Some(session) = self.get_auth() {
            req = apply_web_remix_auth(req, &session);
        }

        let resp = req
            .send()
            .await
            .map_err(|e| YtMusicError::Network(format!("Request to {endpoint} failed: {e}")))?;

        let status = resp.status();
        let text = resp
            .text()
            .await
            .map_err(|e| YtMusicError::Network(format!("Reading body from {endpoint} failed: {e}")))?;

        if !status.is_success() {
            return Err(YtMusicError::Api(format!(
                "InnerTube {endpoint} returned HTTP {status}"
            )));
        }

        let json: Value = serde_json::from_str(&text)
            .map_err(|e| YtMusicError::Parse(format!("Invalid JSON from {endpoint}: {e}")))?;

        self.update_visitor_data_from(&json);
        Ok(json)
    }

    pub async fn browse(
        &self,
        browse_id: Option<&str>,
        continuation: Option<&str>,
    ) -> Result<Value, YtMusicError> {
        let vd = self.visitor_data();
        let mut body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
        });
        if let Some(id) = browse_id {
            if !id.is_empty() {
                body["browseId"] = Value::String(id.to_string());
            }
        }
        if let Some(c) = continuation {
            if !c.is_empty() {
                body["continuation"] = Value::String(c.to_string());
            }
        }
        self.post_web_remix("browse", body, continuation).await
    }

    pub async fn search(
        &self,
        query: &str,
        filter: SearchFilter,
        continuation: Option<&str>,
    ) -> Result<Value, YtMusicError> {
        let vd = self.visitor_data();
        let mut body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
        });
        if let Some(c) = continuation {
            body["continuation"] = Value::String(c.to_string());
        } else {
            body["query"] = Value::String(query.to_string());
            if let Some(params) = search_filter_params(filter) {
                body["params"] = Value::String(params.to_string());
            }
        }
        self.post_web_remix("search", body, continuation).await
    }

    pub async fn search_suggestions(&self, input: &str) -> Result<Value, YtMusicError> {
        let vd = self.visitor_data();
        let body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
            "input": input,
        });
        self.post_web_remix("music/get_search_suggestions", body, None)
            .await
    }

    pub async fn public_search_suggestions(&self, input: &str) -> Result<Vec<String>, YtMusicError> {
        let mut u = url::Url::parse("https://suggestqueries.google.com/complete/search")
            .map_err(|e| YtMusicError::Network(format!("Invalid suggestion URL: {e}")))?;
        {
            let mut qp = u.query_pairs_mut();
            qp.append_pair("client", "firefox");
            qp.append_pair("ds", "yt");
            qp.append_pair("hl", &self.hl);
            qp.append_pair("q", input);
        }
        let resp = self
            .http
            .get(u)
            .timeout(Duration::from_secs(8))
            .header("User-Agent", WEB_REMIX_UA)
            .send()
            .await
            .map_err(|e| YtMusicError::Network(e.to_string()))?;
        if !resp.status().is_success() {
            return Err(YtMusicError::Api(format!(
                "Suggestion HTTP {}",
                resp.status()
            )));
        }
        let json: Value = resp
            .json()
            .await
            .map_err(|e| YtMusicError::Parse(e.to_string()))?;
        let arr = json
            .get(1)
            .and_then(|v| v.as_array())
            .cloned()
            .unwrap_or_default();
        Ok(arr
            .into_iter()
            .filter_map(|v| v.as_str().map(|s| s.trim().to_string()))
            .filter(|s| !s.is_empty())
            .collect())
    }

    pub async fn next_radio(
        &self,
        video_id: &str,
        playlist_id: Option<&str>,
    ) -> Result<Value, YtMusicError> {
        let vd = self.visitor_data();
        let plist = playlist_id
            .map(|s| s.to_string())
            .unwrap_or_else(|| format!("RDAMVM{video_id}"));
        let body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
            "videoId": video_id,
            "playlistId": plist,
            "isAudioOnly": true,
            "enablePersistentPlaylistPanel": true,
        });
        self.post_web_remix("next", body, None).await
    }

    pub async fn fetch_account_menu(&self) -> Result<Value, YtMusicError> {
        let vd = self.visitor_data();
        let body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
            "deviceTheme": "DEVICE_THEME_SUPPORTED",
            "userInterfaceTheme": "USER_INTERFACE_THEME_DARK",
        });
        self.post_web_remix("account/account_menu", body, None).await
    }

    pub async fn like_video(&self, video_id: &str, liked: bool) -> Result<(), YtMusicError> {
        if !self.is_signed_in() {
            return Ok(());
        }
        let vd = self.visitor_data();
        let endpoint = if liked { "like/like" } else { "like/removelike" };
        let body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
            "target": { "videoId": video_id },
        });
        let _ = self.post_web_remix(endpoint, body, None).await?;
        Ok(())
    }

    pub async fn create_remote_playlist(&self, title: &str) -> Result<String, YtMusicError> {
        if !self.is_signed_in() {
            return Err(YtMusicError::Api("Inicia sesión con Google primero".into()));
        }
        let vd = self.visitor_data();
        let body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
            "title": title,
            "privacyStatus": "PRIVATE",
        });
        let json = self.post_web_remix("playlist/create", body, None).await?;
        json.get("playlistId")
            .and_then(|v| v.as_str())
            .map(|s| s.to_string())
            .ok_or_else(|| YtMusicError::Parse("No playlistId returned".into()))
    }

    pub async fn add_video_to_remote_playlist(
        &self,
        playlist_id: &str,
        video_id: &str,
    ) -> Result<(), YtMusicError> {
        if !self.is_signed_in() {
            return Err(YtMusicError::Api("Inicia sesión con Google primero".into()));
        }
        let normalized = playlist_id.strip_prefix("VL").unwrap_or(playlist_id);
        let vd = self.visitor_data();
        let body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
            "playlistId": normalized,
            "actions": [{
                "action": "ACTION_ADD_VIDEO",
                "addedVideoId": video_id,
            }],
        });
        let _ = self.post_web_remix("browse/edit_playlist", body, None).await?;
        Ok(())
    }

    pub async fn remove_video_from_remote_playlist(
        &self,
        playlist_id: &str,
        video_id: &str,
    ) -> Result<(), YtMusicError> {
        if !self.is_signed_in() {
            return Err(YtMusicError::Api("Inicia sesión con Google primero".into()));
        }
        let normalized = playlist_id.strip_prefix("VL").unwrap_or(playlist_id);
        let vd = self.visitor_data();
        let body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
            "playlistId": normalized,
            "actions": [{
                "action": "ACTION_REMOVE_VIDEO_BY_VIDEO_ID",
                "removedVideoId": video_id,
            }],
        });
        let _ = self.post_web_remix("browse/edit_playlist", body, None).await?;
        Ok(())
    }

    pub async fn delete_remote_playlist(&self, playlist_id: &str) -> Result<(), YtMusicError> {
        if !self.is_signed_in() {
            return Err(YtMusicError::Api("Inicia sesión con Google primero".into()));
        }
        let normalized = playlist_id.strip_prefix("VL").unwrap_or(playlist_id);
        let vd = self.visitor_data();
        let body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
            "playlistId": normalized,
        });
        let _ = self.post_web_remix("playlist/delete", body, None).await?;
        Ok(())
    }

    pub async fn fetch_authenticated_tracking(
        &self,
        video_id: &str,
    ) -> Result<(Option<String>, Option<String>), YtMusicError> {
        if !self.is_signed_in() {
            return Ok((None, None));
        }
        let vd = self.visitor_data();
        let body = json!({
            "context": web_remix_context(&self.hl, &self.gl, vd.as_deref()),
            "videoId": video_id,
            "contentCheckOk": true,
            "racyCheckOk": true,
        });
        let json = self.post_web_remix("player", body, None).await?;
        let playback_url = json
            .pointer("/playbackTracking/videostatsPlaybackUrl/baseUrl")
            .and_then(|v| v.as_str())
            .map(|s| s.to_string());
        let watchtime_url = json
            .pointer("/playbackTracking/videostatsWatchtimeUrl/baseUrl")
            .and_then(|v| v.as_str())
            .map(|s| s.to_string());
        Ok((playback_url, watchtime_url))
    }

    pub async fn send_playback_stat(
        &self,
        base_url: &str,
        cpn: &str,
        watchtime_secs: Option<u32>,
    ) -> Result<(), YtMusicError> {
        let Some(session) = self.get_auth() else {
            return Ok(());
        };
        let normalized = base_url.replace("https://s.youtube.com", WEB_REMIX_ORIGIN);
        let mut parsed = url::Url::parse(&normalized)
            .map_err(|e| YtMusicError::Network(format!("Invalid tracking URL: {e}")))?;
        let existing_keys: std::collections::HashSet<String> = parsed
            .query_pairs()
            .map(|(k, _)| k.into_owned())
            .collect();
        {
            let mut qp = parsed.query_pairs_mut();
            if !existing_keys.contains("ver") {
                qp.append_pair("ver", "2");
            }
            if !existing_keys.contains("cpn") {
                qp.append_pair("cpn", cpn);
            }
            if !existing_keys.contains("c") {
                qp.append_pair("c", "WEB_REMIX");
            }
            if !existing_keys.contains("cver") {
                qp.append_pair("cver", "1.20261213.16.00");
            }
            if !existing_keys.contains("el") {
                qp.append_pair("el", "detailpage");
            }
            if !existing_keys.contains("fmt") {
                qp.append_pair("fmt", "140");
            }
            if let Some(secs) = watchtime_secs {
                let s = secs.to_string();
                qp.append_pair("st", "0");
                qp.append_pair("et", &s);
                qp.append_pair("cmt", &s);
                qp.append_pair("state", "playing");
            } else if !existing_keys.contains("cmt") {
                qp.append_pair("cmt", "0");
            }
        }

        let mut req = self
            .http
            .get(parsed)
            .header("Origin", WEB_REMIX_ORIGIN)
            .header("Referer", format!("{WEB_REMIX_ORIGIN}/"))
            .header("User-Agent", WEB_REMIX_UA);
        req = apply_web_remix_auth(req, &session);

        let resp = req
            .send()
            .await
            .map_err(|e| YtMusicError::Network(format!("Playback stat failed: {e}")))?;
        if !resp.status().is_success() && resp.status().as_u16() != 204 {
            return Err(YtMusicError::Api(format!(
                "Playback stat HTTP {}",
                resp.status()
            )));
        }
        Ok(())
    }
}
