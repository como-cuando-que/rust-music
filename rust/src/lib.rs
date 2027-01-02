pub mod innertube;
pub mod models;
pub mod queue;
pub mod storage;

use crate::innertube::artwork::{fetch_animated_artwork, resolve_animated_artwork_mp4_url};
use crate::innertube::auth::AuthSession;
use crate::innertube::lyrics::{
    fetch_lyrics, fetch_lyrics_with_options, probe_all_lyrics_providers,
    probe_single_lyrics_provider, LyricsCache,
};
use crate::innertube::parser::{
    looks_like_video_title, merge_and_organize_all_search, normalize_for_match, parse_account_info,
    parse_album, parse_artist, parse_home_or_explore, parse_next_radio, parse_playlist,
    parse_remote_history, parse_remote_playlists, parse_search, parse_suggestions,
    pick_best_studio_candidate,
};
use crate::innertube::stream::{
    fetch_stream_chunk as resolve_chunk, resolve_audio_stream, resolve_audio_stream_fallback,
    StreamCache,
};
use crate::innertube::InnerTubeClient;
use crate::models::{
    AccountInfo, AlbumDetail, AnimatedArtwork, ArtistDetail, BrowseCard, DownloadOrigin,
    DownloadStatus, DownloadedTrack, HomePage, ItemKind, LocalPlaylist, LyricsProviderCandidate,
    LyricsQueryOptions, LyricsResult, PlaylistDetail, QueueState, SearchFilter, SearchResult,
    StreamInfo, Track, YtMusicError,
};
use crate::queue::QueueManager;
use crate::storage::Storage;
use parking_lot::RwLock;
use rand::seq::SliceRandom;
use rand::Rng;
use std::collections::HashMap;
use std::sync::Arc;
use tokio::runtime::{Builder, Runtime};

uniffi::setup_scaffolding!();

fn generate_cpn() -> String {
    const CHARS: &[u8] = b"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_";
    let mut rng = rand::thread_rng();
    (0..16)
        .map(|_| CHARS[rng.gen_range(0..CHARS.len())] as char)
        .collect()
}

type TrackingUrls = (Option<String>, Option<String>);

#[derive(uniffi::Object)]
pub struct YtMusicEngine {
    rt: Runtime,
    client: InnerTubeClient,
    stream_cache: StreamCache,
    lyrics_cache: LyricsCache,
    tracking_cache: RwLock<HashMap<String, TrackingUrls>>,
    cpn_map: RwLock<HashMap<String, String>>,
    storage: Storage,
    queue: QueueManager,
}

#[uniffi::export]
impl YtMusicEngine {
    #[uniffi::constructor]
    pub fn new(db_path: String, hl: String, gl: String) -> Result<Arc<Self>, YtMusicError> {
        let rt = Builder::new_multi_thread()
            .worker_threads(4)
            .enable_all()
            .build()
            .map_err(|e| YtMusicError::Network(format!("Tokio runtime init failed: {e}")))?;
        let client = InnerTubeClient::new(hl, gl)?;
        let storage = Storage::open(&db_path)?;
        if let Ok(Some(saved_auth)) = storage.load_auth_session() {
            client.set_auth(Some(saved_auth));
        }
        Ok(Arc::new(Self {
            rt,
            client,
            stream_cache: StreamCache::new(),
            lyrics_cache: LyricsCache::new(),
            tracking_cache: RwLock::new(HashMap::new()),
            cpn_map: RwLock::new(HashMap::new()),
            storage,
            queue: QueueManager::new(),
        }))
    }

    // --- Google Account Auth & Sync ---

    pub fn sign_in_with_cookies(
        &self,
        cookie: String,
        data_sync_id: Option<String>,
        visitor_data: Option<String>,
    ) -> Result<AccountInfo, YtMusicError> {
        let session = AuthSession {
            cookie: cookie.trim().to_string(),
            data_sync_id: data_sync_id.filter(|s| !s.trim().is_empty()),
            visitor_data: visitor_data.filter(|s| !s.trim().is_empty()),
            account_name: None,
            account_handle: None,
            account_avatar: None,
        };
        self.client.set_auth(Some(session.clone()));

        let info = self
            .rt
            .block_on(async { self.client.fetch_account_menu().await })
            .map(|j| parse_account_info(&j))
            .unwrap_or(AccountInfo {
                signed_in: true,
                name: None,
                handle: None,
                avatar_url: None,
            });

        let saved = AuthSession {
            account_name: info.name.clone(),
            account_handle: info.handle.clone(),
            account_avatar: info.avatar_url.clone(),
            ..session
        };
        self.storage.save_auth_session(&saved)?;
        self.client.set_auth(Some(saved));
        Ok(info)
    }

    pub fn sign_out(&self) -> Result<(), YtMusicError> {
        self.client.set_auth(None);
        self.storage.clear_auth_session()?;
        Ok(())
    }

    pub fn get_account_info(&self) -> AccountInfo {
        if let Some(auth) = self.client.get_auth() {
            AccountInfo {
                signed_in: true,
                name: auth.account_name,
                handle: auth.account_handle,
                avatar_url: auth.account_avatar,
            }
        } else {
            AccountInfo {
                signed_in: false,
                name: None,
                handle: None,
                avatar_url: None,
            }
        }
    }

    pub fn refresh_account_info(&self) -> Result<AccountInfo, YtMusicError> {
        let Some(existing) = self.client.get_auth() else {
            return Ok(AccountInfo {
                signed_in: false,
                name: None,
                handle: None,
                avatar_url: None,
            });
        };
        let json = self
            .rt
            .block_on(async { self.client.fetch_account_menu().await })?;
        let parsed = parse_account_info(&json);
        let updated = AuthSession {
            account_name: parsed.name.clone().or(existing.account_name),
            account_handle: parsed.handle.clone().or(existing.account_handle),
            account_avatar: parsed.avatar_url.clone().or(existing.account_avatar),
            ..existing
        };
        self.storage.save_auth_session(&updated)?;
        self.client.set_auth(Some(updated.clone()));
        Ok(AccountInfo {
            signed_in: true,
            name: updated.account_name,
            handle: updated.account_handle,
            avatar_url: updated.account_avatar,
        })
    }

    pub fn get_remote_playlists(&self) -> Result<Vec<BrowseCard>, YtMusicError> {
        self.rt.block_on(async {
            let json = self
                .client
                .browse(Some("FEmusic_liked_playlists"), None)
                .await?;
            Ok(parse_remote_playlists(&json))
        })
    }

    pub fn get_remote_liked_tracks(&self) -> Result<Vec<Track>, YtMusicError> {
        let tracks = self.rt.block_on(async {
            let json = self.client.browse(Some("VLLM"), None).await?;
            Ok::<Vec<Track>, YtMusicError>(
                parse_playlist(&json, "VLLM")
                    .map(|p| p.tracks)
                    .unwrap_or_default(),
            )
        })?;
        let _ = self.storage.sync_remote_likes(&tracks);
        Ok(tracks)
    }

    pub fn sync_remote_likes(&self) -> Result<u32, YtMusicError> {
        if !self.client.is_signed_in() {
            return Ok(0);
        }
        let tracks = self.get_remote_liked_tracks()?;
        Ok(tracks.len() as u32)
    }

    pub fn get_remote_history(&self) -> Result<Vec<Track>, YtMusicError> {
        self.rt.block_on(async {
            let json = self.client.browse(Some("FEmusic_history"), None).await?;
            Ok(parse_remote_history(&json))
        })
    }

    pub fn create_remote_playlist(&self, title: String) -> Result<String, YtMusicError> {
        self.rt
            .block_on(self.client.create_remote_playlist(title.trim()))
    }

    pub fn add_track_to_remote_playlist(
        &self,
        playlist_id: String,
        video_id: String,
    ) -> Result<(), YtMusicError> {
        self.rt
            .block_on(self.client.add_video_to_remote_playlist(&playlist_id, &video_id))
    }

    pub fn remove_track_from_remote_playlist(
        &self,
        playlist_id: String,
        video_id: String,
    ) -> Result<(), YtMusicError> {
        self.rt
            .block_on(self.client.remove_video_from_remote_playlist(&playlist_id, &video_id))
    }

    pub fn delete_remote_playlist(&self, playlist_id: String) -> Result<(), YtMusicError> {
        self.rt
            .block_on(self.client.delete_remote_playlist(&playlist_id))
    }

    pub fn report_playback_start(&self, video_id: String) -> Result<(), YtMusicError> {
        if !self.client.is_signed_in() {
            return Ok(());
        }
        let cached_urls = self.tracking_cache.read().get(&video_id).cloned();
        let (playback_url, watchtime_url) = match cached_urls {
            Some(pair) => pair,
            None => {
                let auth_pair = self
                    .rt
                    .block_on(self.client.fetch_authenticated_tracking(&video_id))
                    .unwrap_or((None, None));
                let pair = if auth_pair.0.is_some() || auth_pair.1.is_some() {
                    auth_pair
                } else {
                    let info = self.stream_cache.get(&video_id).or_else(|| {
                        self.rt
                            .block_on(resolve_audio_stream(&self.client, &self.stream_cache, &video_id))
                            .ok()
                    });
                    match info {
                        Some(s) => (s.playback_url, s.watchtime_url),
                        None => (None, None),
                    }
                };
                self.tracking_cache
                    .write()
                    .insert(video_id.clone(), pair.clone());
                pair
            }
        };
        let _ = watchtime_url;
        let Some(base_url) = playback_url else {
            return Ok(());
        };
        let cpn = generate_cpn();
        self.cpn_map.write().insert(video_id, cpn.clone());
        self.rt
            .block_on(self.client.send_playback_stat(&base_url, &cpn, None))
    }

    pub fn report_watchtime(&self, video_id: String, elapsed_secs: u32) -> Result<(), YtMusicError> {
        if !self.client.is_signed_in() {
            return Ok(());
        }
        let watchtime_url = self
            .tracking_cache
            .read()
            .get(&video_id)
            .and_then(|pair| pair.1.clone())
            .or_else(|| self.stream_cache.get(&video_id).and_then(|s| s.watchtime_url));
        let Some(base_url) = watchtime_url else {
            return Ok(());
        };
        let cpn = self
            .cpn_map
            .read()
            .get(&video_id)
            .cloned()
            .unwrap_or_else(generate_cpn);
        self.rt
            .block_on(self.client.send_playback_stat(&base_url, &cpn, Some(elapsed_secs)))
    }

    pub fn get_lyrics(
        &self,
        video_id: String,
        title: String,
        artist: String,
        duration_ms: Option<u64>,
    ) -> Result<LyricsResult, YtMusicError> {
        if let Some(manual) = self.lyrics_cache.get_manual(&video_id) {
            return Ok(manual);
        }
        if let Ok(Some(offline)) = self.storage.get_offline_lyrics(&video_id) {
            return Ok(offline);
        }
        self.rt.block_on(fetch_lyrics(
            &self.client,
            &self.lyrics_cache,
            &video_id,
            &title,
            &artist,
            duration_ms,
        ))
    }

    pub fn get_lyrics_with_options(
        &self,
        video_id: String,
        title: String,
        artist: String,
        duration_ms: Option<u64>,
        options: LyricsQueryOptions,
    ) -> Result<LyricsResult, YtMusicError> {
        if let Some(manual) = self.lyrics_cache.get_manual(&video_id) {
            return Ok(manual);
        }
        let is_single_override = options.enabled_providers.len() == 1;
        if !is_single_override {
            if let Ok(Some(offline)) = self.storage.get_offline_lyrics(&video_id) {
                return Ok(offline);
            }
        }
        let res = self.rt.block_on(fetch_lyrics_with_options(
            &self.client,
            &self.lyrics_cache,
            &video_id,
            &title,
            &artist,
            duration_ms,
            &options,
        ));
        if res.is_err() {
            if let Ok(Some(offline)) = self.storage.get_offline_lyrics(&video_id) {
                return Ok(offline);
            }
        }
        res
    }

    pub fn prefetch_and_save_offline_lyrics(
        &self,
        video_id: String,
        title: String,
        artist: String,
        duration_ms: Option<u64>,
        options: LyricsQueryOptions,
    ) -> bool {
        if let Ok(Some(_)) = self.storage.get_offline_lyrics(&video_id) {
            let _ = self.storage.update_download_extras(&video_id, None, true);
            return true;
        }
        let fetched = self.rt.block_on(fetch_lyrics_with_options(
            &self.client,
            &self.lyrics_cache,
            &video_id,
            &title,
            &artist,
            duration_ms,
            &options,
        ));
        if let Ok(result) = fetched {
            if !result.lines.is_empty() && self.storage.save_offline_lyrics(&video_id, &result).is_ok()
            {
                let _ = self.storage.update_download_extras(&video_id, None, true);
                return true;
            }
        }
        false
    }

    pub fn clear_lyrics_cache(&self) {
        self.lyrics_cache.clear();
    }

    pub fn probe_lyrics_provider(
        &self,
        video_id: String,
        title: String,
        artist: String,
        duration_ms: Option<u64>,
        provider_id: String,
        options: LyricsQueryOptions,
    ) -> LyricsProviderCandidate {
        self.rt.block_on(probe_single_lyrics_provider(
            &self.client,
            &self.lyrics_cache,
            &video_id,
            &title,
            &artist,
            duration_ms,
            &provider_id,
            &options,
        ))
    }

    pub fn probe_all_lyrics_providers(
        &self,
        video_id: String,
        title: String,
        artist: String,
        duration_ms: Option<u64>,
        options: LyricsQueryOptions,
    ) -> Vec<LyricsProviderCandidate> {
        self.rt.block_on(probe_all_lyrics_providers(
            &self.client,
            &self.lyrics_cache,
            &video_id,
            &title,
            &artist,
            duration_ms,
            &options,
        ))
    }

    pub fn set_manual_lyrics(&self, video_id: String, result: LyricsResult) {
        if matches!(self.storage.get_downloaded_track(&video_id), Ok(Some(_))) {
            let _ = self.storage.save_offline_lyrics(&video_id, &result);
            let _ = self.storage.update_download_extras(&video_id, None, true);
        }
        self.lyrics_cache.put_manual(&video_id, result);
    }

    pub fn clear_manual_lyrics(&self, video_id: String) {
        self.lyrics_cache.clear_manual(&video_id);
    }

    pub fn get_home(&self) -> Result<HomePage, YtMusicError> {
        self.rt.block_on(async {
            let json = self.client.browse(Some("FEmusic_home"), None).await?;
            Ok(parse_home_or_explore(&json))
        })
    }

    pub fn get_explore(&self) -> Result<HomePage, YtMusicError> {
        self.rt.block_on(async {
            let json = self.client.browse(Some("FEmusic_explore"), None).await?;
            Ok(parse_home_or_explore(&json))
        })
    }

    pub fn get_home_continuation(&self, token: String) -> Result<HomePage, YtMusicError> {
        self.rt.block_on(async {
            let json = self.client.browse(None, Some(&token)).await?;
            Ok(parse_home_or_explore(&json))
        })
    }

    pub fn search(&self, query: String, filter: SearchFilter) -> Result<SearchResult, YtMusicError> {
        let trimmed = query.trim().to_string();
        if trimmed.is_empty() {
            return Ok(SearchResult {
                query: String::new(),
                shelves: vec![],
                continuation: None,
            });
        }
        let _ = self.storage.save_search_query(&trimmed);
        self.rt.block_on(async {
            if filter == SearchFilter::All {
                let (all_res, songs_res) = tokio::join!(
                    self.client.search(&trimmed, SearchFilter::All, None),
                    self.client.search(&trimmed, SearchFilter::Songs, None)
                );
                let parsed_all = parse_search(&all_res?, &trimmed);
                let parsed_songs = songs_res.ok().map(|j| parse_search(&j, &trimmed));
                Ok(merge_and_organize_all_search(
                    parsed_all,
                    parsed_songs,
                    &trimmed,
                ))
            } else {
                let json = self.client.search(&trimmed, filter, None).await?;
                Ok(parse_search(&json, &trimmed))
            }
        })
    }

    pub fn search_continuation(&self, token: String) -> Result<SearchResult, YtMusicError> {
        let trimmed = token.trim();
        if trimmed.is_empty() {
            return Ok(SearchResult {
                query: String::new(),
                shelves: vec![],
                continuation: None,
            });
        }
        self.rt.block_on(async {
            let json = self
                .client
                .search("", SearchFilter::All, Some(trimmed))
                .await?;
            Ok(parse_search(&json, ""))
        })
    }

    pub fn get_search_suggestions(&self, input: String) -> Result<Vec<String>, YtMusicError> {
        let trimmed = input.trim();
        if trimmed.is_empty() {
            return Ok(vec![]);
        }
        self.rt.block_on(async {
            if let Ok(json) = self.client.search_suggestions(trimmed).await {
                let parsed = parse_suggestions(&json);
                if !parsed.is_empty() {
                    return Ok(parsed);
                }
            }
            Ok(self
                .client
                .public_search_suggestions(trimmed)
                .await
                .unwrap_or_default())
        })
    }

    pub fn get_album(&self, browse_id: String) -> Result<AlbumDetail, YtMusicError> {
        self.rt.block_on(async {
            let json = self.client.browse(Some(&browse_id), None).await?;
            let mut album = parse_album(&json, &browse_id)
                .ok_or_else(|| YtMusicError::NotFound(format!("Album {browse_id} not parsed")))?;

            // Guarantee studio/album versions if YouTube Music substituted an OMV inside the album
            let flagged_indices: Vec<usize> = album
                .tracks
                .iter()
                .enumerate()
                .filter(|(_, t)| t.is_video || looks_like_video_title(&t.title))
                .map(|(i, _)| i)
                .collect();

            if !flagged_indices.is_empty() {
                // Step 1: Try the album's official audio playlist (OLAK5uy_...) via next_radio
                if let (Some(first_vid), Some(pid)) = (
                    album.tracks.first().map(|t| t.video_id.clone()),
                    album.playlist_id.clone(),
                ) {
                    if let Ok(Ok(radio_json)) = tokio::time::timeout(
                        std::time::Duration::from_millis(1200),
                        self.client.next_radio(&first_vid, Some(&pid)),
                    )
                    .await
                    {
                        let audio_tracks = parse_next_radio(&radio_json);
                        for &idx in &flagged_indices {
                            let cur = &album.tracks[idx];
                            let cur_norm = normalize_for_match(
                                &crate::innertube::lyrics::clean_title(&cur.title),
                            );
                            if let Some(replacement) = audio_tracks.get(idx).filter(|cand| {
                                !cand.is_video
                                    && normalize_for_match(
                                        &crate::innertube::lyrics::clean_title(&cand.title),
                                    ) == cur_norm
                            }) {
                                let mut fixed = replacement.clone();
                                if fixed.album_title.is_none() {
                                    fixed.album_title = Some(album.title.clone());
                                }
                                if fixed.album_browse_id.is_none() {
                                    fixed.album_browse_id = Some(album.browse_id.clone());
                                }
                                album.tracks[idx] = fixed;
                            }
                        }
                    }
                }

                // Step 2: For any still-flagged track (up to 3 in parallel), search Songs (ATV only)
                let still_flagged: Vec<usize> = flagged_indices
                    .into_iter()
                    .filter(|&i| {
                        let t = &album.tracks[i];
                        t.is_video || looks_like_video_title(&t.title)
                    })
                    .take(3)
                    .collect();
                for idx in still_flagged {
                    let src = album.tracks[idx].clone();
                    if let Some(resolved) = self
                        .resolve_studio_track_async(&src, Some(&album.browse_id), Some(&album.title))
                        .await
                    {
                        album.tracks[idx] = resolved;
                    }
                }
            }

            Ok(album)
        })
    }

    pub fn resolve_studio_track(&self, track: Track) -> Track {
        if !track.is_video && !looks_like_video_title(&track.title) {
            return track;
        }
        if let Ok(Some(cached)) = self.storage.get_studio_track_cache(&track.video_id) {
            return cached.unwrap_or(track);
        }
        let resolved = self.rt.block_on(self.resolve_studio_track_async(
            &track,
            track.album_browse_id.as_deref(),
            track.album_title.as_deref(),
        ));
        resolved.unwrap_or(track)
    }

    pub fn get_artist(&self, browse_id: String) -> Result<ArtistDetail, YtMusicError> {
        self.rt.block_on(async {
            let json = self.client.browse(Some(&browse_id), None).await?;
            parse_artist(&json, &browse_id)
                .ok_or_else(|| YtMusicError::NotFound(format!("Artist {browse_id} not parsed")))
        })
    }

    pub fn get_playlist(&self, browse_id: String) -> Result<PlaylistDetail, YtMusicError> {
        let normalized = if browse_id.starts_with("PL")
            || browse_id.starts_with("RDCLAK")
            || browse_id.starts_with("OLAK")
        {
            format!("VL{browse_id}")
        } else {
            browse_id.clone()
        };
        self.rt.block_on(async {
            let json = self.client.browse(Some(&normalized), None).await?;
            parse_playlist(&json, &normalized)
                .ok_or_else(|| YtMusicError::NotFound(format!("Playlist {normalized} not parsed")))
        })
    }

    pub fn get_radio_queue(&self, video_id: String) -> Result<Vec<Track>, YtMusicError> {
        self.rt.block_on(async {
            let json = self.client.next_radio(&video_id, None).await?;
            Ok(parse_next_radio(&json))
        })
    }

    pub fn get_stream_info(&self, video_id: String) -> Result<StreamInfo, YtMusicError> {
        self.rt
            .block_on(resolve_audio_stream(&self.client, &self.stream_cache, &video_id))
    }

    pub fn get_stream_info_fallback(&self, video_id: String) -> Result<StreamInfo, YtMusicError> {
        self.rt.block_on(resolve_audio_stream_fallback(
            &self.client,
            &self.stream_cache,
            &video_id,
        ))
    }

    pub fn fetch_stream_chunk(
        &self,
        url: String,
        user_agent: String,
        start: u64,
        end: u64,
    ) -> Result<Vec<u8>, YtMusicError> {
        self.rt
            .block_on(resolve_chunk(&self.client, &url, &user_agent, start, end))
    }

    pub fn invalidate_stream_cache(&self, video_id: String) {
        self.stream_cache.invalidate(&video_id);
    }

    // --- Queue operations ---

    pub fn queue_set(&self, tracks: Vec<Track>, start_index: i32) -> QueueState {
        self.queue.set_queue(tracks, start_index)
    }

    pub fn queue_append(&self, tracks: Vec<Track>) -> QueueState {
        self.queue.append_tracks(tracks)
    }

    pub fn queue_play_next(&self, track: Track) -> QueueState {
        self.queue.play_next(track)
    }

    pub fn queue_remove(&self, index: i32) -> QueueState {
        self.queue.remove_at(index)
    }

    pub fn queue_move(&self, from: i32, to: i32) -> QueueState {
        self.queue.move_track(from, to)
    }

    pub fn queue_set_index(&self, index: i32) -> QueueState {
        self.queue.set_current_index(index)
    }

    pub fn queue_toggle_shuffle(&self) -> QueueState {
        self.queue.toggle_shuffle()
    }

    pub fn queue_cycle_repeat(&self) -> QueueState {
        self.queue.cycle_repeat_mode()
    }

    pub fn queue_state(&self) -> QueueState {
        self.queue.get_state()
    }

    // --- Local SQLite Library ---

    pub fn toggle_like(&self, track: Track) -> Result<bool, YtMusicError> {
        let new_liked = self.storage.toggle_like(&track)?;
        if self.client.is_signed_in() {
            let _ = self.rt.block_on(self.client.like_video(&track.video_id, new_liked));
        }
        Ok(new_liked)
    }

    pub fn is_liked(&self, video_id: String) -> Result<bool, YtMusicError> {
        self.storage.is_liked(&video_id)
    }

    pub fn get_liked_tracks(&self) -> Result<Vec<Track>, YtMusicError> {
        self.storage.get_liked_tracks()
    }

    pub fn record_play(&self, track: Track) -> Result<(), YtMusicError> {
        self.storage.record_play(&track)
    }

    pub fn get_play_history(&self, limit: u32) -> Result<Vec<Track>, YtMusicError> {
        self.storage.get_play_history(limit)
    }

    pub fn get_most_played_tracks(&self, limit: u32) -> Result<Vec<Track>, YtMusicError> {
        self.storage.get_most_played_tracks(limit)
    }

    pub fn clear_play_history(&self) -> Result<(), YtMusicError> {
        self.storage.clear_play_history()
    }

    pub fn create_playlist(&self, name: String) -> Result<LocalPlaylist, YtMusicError> {
        self.storage.create_playlist(&name)
    }

    pub fn rename_playlist(&self, id: i64, name: String) -> Result<(), YtMusicError> {
        self.storage.rename_playlist(id, &name)
    }

    pub fn delete_playlist(&self, id: i64) -> Result<(), YtMusicError> {
        self.storage.delete_playlist(id)
    }

    pub fn get_local_playlists(&self) -> Result<Vec<LocalPlaylist>, YtMusicError> {
        self.storage.list_playlists()
    }

    pub fn get_local_playlist(&self, id: i64) -> Result<PlaylistDetail, YtMusicError> {
        self.storage.get_local_playlist_detail(id)
    }

    pub fn add_track_to_playlist(&self, playlist_id: i64, track: Track) -> Result<(), YtMusicError> {
        self.storage.add_track_to_playlist(playlist_id, &track)
    }

    pub fn remove_track_from_playlist(
        &self,
        playlist_id: i64,
        video_id: String,
    ) -> Result<(), YtMusicError> {
        self.storage.remove_track_from_playlist(playlist_id, &video_id)
    }

    pub fn get_search_history(&self) -> Result<Vec<String>, YtMusicError> {
        self.storage.get_search_history(20)
    }

    pub fn delete_search_query(&self, query: String) -> Result<(), YtMusicError> {
        self.storage.delete_search_query(&query)
    }

    pub fn clear_search_history(&self) -> Result<(), YtMusicError> {
        self.storage.clear_search_history()
    }

    // --- Offline Downloads & Exclusive Local Downloads Playlist ---

    pub fn ensure_downloads_playlist(&self) -> Result<LocalPlaylist, YtMusicError> {
        self.storage.ensure_downloads_playlist()
    }

    pub fn get_downloads_playlist_id(&self) -> Result<Option<i64>, YtMusicError> {
        self.storage.get_downloads_playlist_id()
    }

    pub fn register_download_track(
        &self,
        track: Track,
        origin: DownloadOrigin,
    ) -> Result<DownloadedTrack, YtMusicError> {
        self.storage.register_download_track(&track, origin)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn update_download_status(
        &self,
        video_id: String,
        status: DownloadStatus,
        file_path: Option<String>,
        cover_path: Option<String>,
        mime_type: Option<String>,
        bitrate: u64,
        file_size_bytes: u64,
    ) -> Result<(), YtMusicError> {
        self.storage.update_download_status(
            &video_id,
            status,
            file_path.as_deref(),
            cover_path.as_deref(),
            mime_type.as_deref(),
            bitrate,
            file_size_bytes,
        )
    }

    pub fn update_download_extras(
        &self,
        video_id: String,
        animated_cover_path: Option<String>,
        has_lyrics: bool,
    ) -> Result<(), YtMusicError> {
        self.storage
            .update_download_extras(&video_id, animated_cover_path.as_deref(), has_lyrics)
    }

    pub fn remove_downloaded_track(
        &self,
        video_id: String,
    ) -> Result<Option<DownloadedTrack>, YtMusicError> {
        self.storage.remove_downloaded_track(&video_id)
    }

    pub fn get_downloaded_tracks(&self) -> Result<Vec<DownloadedTrack>, YtMusicError> {
        self.storage.get_downloaded_tracks()
    }

    pub fn compute_auto_download_deficit(&self, target_limit: u32) -> Result<u32, YtMusicError> {
        self.storage.compute_auto_download_deficit(target_limit)
    }

    pub fn clear_downloads_for_regeneration(
        &self,
        include_manual: bool,
    ) -> Result<Vec<DownloadedTrack>, YtMusicError> {
        self.storage.clear_downloads_for_regeneration(include_manual)
    }

    pub fn collect_auto_download_candidates(
        &self,
        count: u32,
        include_recommendations: bool,
        exclude_ids: Vec<String>,
    ) -> Result<Vec<Track>, YtMusicError> {
        let target = count as usize;
        if target == 0 {
            return Ok(vec![]);
        }

        let mut excluded: std::collections::HashSet<String> = exclude_ids.into_iter().collect();
        if let Ok(existing) = self.storage.get_downloaded_tracks() {
            for d in existing {
                if d.status != DownloadStatus::Failed {
                    excluded.insert(d.track.video_id);
                }
            }
        }

        // 1. Gather user's Likes and Most Played / History pools
        let mut likes_pool: Vec<Track> = self.storage.get_liked_tracks().unwrap_or_default();
        let mut most_played_pool: Vec<Track> = self
            .storage
            .get_most_played_tracks(200)
            .unwrap_or_default();

        if self.client.is_signed_in() {
            if let Ok(rem_likes) = self.get_remote_liked_tracks() {
                likes_pool.extend(rem_likes);
            }
            if let Ok(rem_hist) = self.get_remote_history() {
                most_played_pool.extend(rem_hist);
            }
        }

        // Dedupe each pool preserving priority, then lightly shuffle inside top/rest buckets
        let dedupe_pool = |raw: Vec<Track>| -> Vec<Track> {
            let mut seen = std::collections::HashSet::new();
            let mut out = Vec::new();
            for tr in raw {
                if !tr.video_id.trim().is_empty() && seen.insert(tr.video_id.clone()) {
                    out.push(tr);
                }
            }
            out
        };
        let mut likes_unique = dedupe_pool(likes_pool);
        let mut played_unique = dedupe_pool(most_played_pool);

        let mut rng = rand::thread_rng();
        let likes_split = likes_unique.len().min(30);
        likes_unique[..likes_split].shuffle(&mut rng);
        if likes_unique.len() > likes_split {
            likes_unique[likes_split..].shuffle(&mut rng);
        }
        let played_split = played_unique.len().min(30);
        played_unique[..played_split].shuffle(&mut rng);
        if played_unique.len() > played_split {
            played_unique[played_split..].shuffle(&mut rng);
        }

        // Interleave Likes + Most Played evenly into user_pool
        let mut user_seen = std::collections::HashSet::new();
        let mut user_pool: Vec<Track> = Vec::new();
        let mut seed_ids: Vec<String> = Vec::new();
        let max_len = likes_unique.len().max(played_unique.len());
        for i in 0..max_len {
            if let Some(tr) = likes_unique.get(i) {
                if !excluded.contains(&tr.video_id) && user_seen.insert(tr.video_id.clone()) {
                    if seed_ids.len() < 24 {
                        seed_ids.push(tr.video_id.clone());
                    }
                    user_pool.push(tr.clone());
                }
            }
            if let Some(tr) = played_unique.get(i) {
                if !excluded.contains(&tr.video_id) && user_seen.insert(tr.video_id.clone()) {
                    if seed_ids.len() < 24 && !seed_ids.contains(&tr.video_id) {
                        seed_ids.push(tr.video_id.clone());
                    }
                    user_pool.push(tr.clone());
                }
            }
        }

        if !include_recommendations {
            return Ok(user_pool.into_iter().take(target).collect());
        }

        // When recommendations are enabled, reserve ~65% for Likes/Most Played and ~35% for discovery
        let user_quota = if user_pool.is_empty() {
            0
        } else {
            ((target * 65) / 100).max(1).min(user_pool.len())
        };
        let mut picked: Vec<Track> = Vec::with_capacity(target);
        let mut leftover_user: Vec<Track> = Vec::new();
        for (idx, tr) in user_pool.into_iter().enumerate() {
            if idx < user_quota {
                excluded.insert(tr.video_id.clone());
                picked.push(tr);
            } else {
                leftover_user.push(tr);
            }
        }

        let push_track =
            |tr: Track, out: &mut Vec<Track>, excl: &mut std::collections::HashSet<String>, seeds: &mut Vec<String>| {
                if out.len() >= target || tr.video_id.trim().is_empty() {
                    return;
                }
                if seeds.len() < 24 && !seeds.contains(&tr.video_id) {
                    seeds.push(tr.video_id.clone());
                }
                if excl.insert(tr.video_id.clone()) {
                    out.push(tr);
                }
            };

        // 2. Personalized radio queues seeded from user's Likes & Most Played
        let mut used_seeds: std::collections::HashSet<String> = std::collections::HashSet::new();
        let mut seed_cursor = 0usize;
        let mut radio_hops = 0usize;
        while picked.len() < target && seed_cursor < seed_ids.len() && radio_hops < 10 {
            let seed = seed_ids[seed_cursor].clone();
            seed_cursor += 1;
            if !used_seeds.insert(seed.clone()) {
                continue;
            }
            radio_hops += 1;
            if let Ok(radio) = self.get_radio_queue(seed) {
                for tr in radio {
                    if seed_ids.len() < 48 && !used_seeds.contains(&tr.video_id) {
                        seed_ids.push(tr.video_id.clone());
                    }
                    push_track(tr, &mut picked, &mut excluded, &mut seed_ids);
                    if picked.len() >= target {
                        break;
                    }
                }
            }
        }

        // 3. Home & Explore shelves
        if picked.len() < target {
            if let Ok(home) = self.get_home() {
                let mut cont = home.continuation;
                let mut shelves = home.shelves;
                let mut hops = 0u8;
                while picked.len() < target && hops < 2 {
                    let Some(tok) = cont.take().filter(|s| !s.is_empty()) else {
                        break;
                    };
                    if let Ok(next_page) = self.get_home_continuation(tok) {
                        shelves.extend(next_page.shelves);
                        cont = next_page.continuation;
                    }
                    hops += 1;
                }
                for shelf in shelves {
                    for card in shelf.items {
                        if matches!(card.kind, ItemKind::Song | ItemKind::Video) {
                            if let Some(vid) = card.video_id {
                                let artist = card
                                    .subtitle
                                    .split('•')
                                    .map(str::trim)
                                    .find(|s| !s.is_empty())
                                    .unwrap_or("")
                                    .to_string();
                                let tr = Track {
                                    video_id: vid,
                                    title: card.title,
                                    artists: if artist.is_empty() {
                                        vec![]
                                    } else {
                                        vec![crate::models::ArtistRef {
                                            name: artist.clone(),
                                            browse_id: card.artist_browse_id,
                                        }]
                                    },
                                    artist_display: artist,
                                    album_title: None,
                                    album_browse_id: None,
                                    duration_ms: card
                                        .duration_text
                                        .as_deref()
                                        .and_then(crate::innertube::parser::parse_duration_ms),
                                    duration_text: card.duration_text,
                                    thumbnail_url: card.thumbnail_url,
                                    is_explicit: false,
                                    is_video: card.kind == ItemKind::Video,
                                };
                                push_track(tr, &mut picked, &mut excluded, &mut seed_ids);
                            }
                        }
                    }
                }
            }
        }

        // 4. Fill remaining with leftover user Likes/Most Played before Explore
        if picked.len() < target {
            for tr in leftover_user {
                if picked.len() >= target {
                    break;
                }
                if excluded.insert(tr.video_id.clone()) {
                    picked.push(tr);
                }
            }
        }

        if picked.len() < target {
            if let Ok(explore) = self.get_explore() {
                for shelf in explore.shelves {
                    for card in shelf.items {
                        if matches!(card.kind, ItemKind::Song | ItemKind::Video) {
                            if let Some(vid) = card.video_id {
                                let artist = card
                                    .subtitle
                                    .split('•')
                                    .map(str::trim)
                                    .find(|s| !s.is_empty())
                                    .unwrap_or("")
                                    .to_string();
                                let tr = Track {
                                    video_id: vid,
                                    title: card.title,
                                    artists: if artist.is_empty() {
                                        vec![]
                                    } else {
                                        vec![crate::models::ArtistRef {
                                            name: artist.clone(),
                                            browse_id: card.artist_browse_id,
                                        }]
                                    },
                                    artist_display: artist,
                                    album_title: None,
                                    album_browse_id: None,
                                    duration_ms: card
                                        .duration_text
                                        .as_deref()
                                        .and_then(crate::innertube::parser::parse_duration_ms),
                                    duration_text: card.duration_text,
                                    thumbnail_url: card.thumbnail_url,
                                    is_explicit: false,
                                    is_video: card.kind == ItemKind::Video,
                                };
                                push_track(tr, &mut picked, &mut excluded, &mut seed_ids);
                            }
                        }
                    }
                }
            }
        }

        // 5. Additional radio expansion if target is large (100-500+)
        while picked.len() < target && seed_cursor < seed_ids.len() && radio_hops < 20 {
            let seed = seed_ids[seed_cursor].clone();
            seed_cursor += 1;
            if !used_seeds.insert(seed.clone()) {
                continue;
            }
            radio_hops += 1;
            if let Ok(radio) = self.get_radio_queue(seed) {
                for tr in radio {
                    if seed_ids.len() < 48 && !used_seeds.contains(&tr.video_id) {
                        seed_ids.push(tr.video_id.clone());
                    }
                    push_track(tr, &mut picked, &mut excluded, &mut seed_ids);
                    if picked.len() >= target {
                        break;
                    }
                }
            }
        }

        Ok(picked)
    }

    // --- Animated Album Artwork (Apple Music public HLS) ---

    pub fn get_animated_artwork(
        &self,
        title: String,
        artist: String,
        album_title: Option<String>,
    ) -> Option<AnimatedArtwork> {
        self.rt.block_on(fetch_animated_artwork(
            &self.client,
            &self.storage,
            &title,
            &artist,
            album_title.as_deref(),
        ))
    }

    pub fn resolve_animated_artwork_mp4_url(&self, m3u8_url: String) -> Option<String> {
        self.rt
            .block_on(resolve_animated_artwork_mp4_url(&self.client, &m3u8_url))
    }
}

impl YtMusicEngine {
    async fn resolve_studio_track_async(
        &self,
        track: &Track,
        expected_album_id: Option<&str>,
        expected_album_title: Option<&str>,
    ) -> Option<Track> {
        if let Ok(Some(cached)) = self.storage.get_studio_track_cache(&track.video_id) {
            return cached;
        }
        let cleaned = crate::innertube::lyrics::clean_title(&track.title);
        let prim_artist = crate::innertube::lyrics::primary_artist_name(&track.artist_display);
        let query = format!("{prim_artist} {cleaned}").trim().to_string();
        if query.is_empty() {
            return None;
        }
        let search_res = tokio::time::timeout(
            std::time::Duration::from_millis(1200),
            self.client.search(&query, SearchFilter::Songs, None),
        )
        .await;
        let Ok(Ok(json)) = search_res else {
            return None;
        };
        let parsed = parse_search(&json, &query);
        let cards: Vec<BrowseCard> = parsed.shelves.into_iter().flat_map(|s| s.items).collect();
        let winner = pick_best_studio_candidate(
            track,
            &cards,
            expected_album_id,
            expected_album_title,
        );
        let _ = self
            .storage
            .save_studio_track_cache(&track.video_id, winner.as_ref());
        winner
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    #[ignore]
    fn test_live_innertube_end_to_end() {
        let engine = YtMusicEngine::new(":memory:".into(), "es".into(), "US".into()).unwrap();

        let home = engine.get_home().unwrap();
        println!("Home shelves: {}", home.shelves.len());
        assert!(!home.shelves.is_empty(), "Home should have shelves");

        let explore = engine.get_explore().unwrap();
        println!("Explore shelves: {}", explore.shelves.len());
        assert!(!explore.shelves.is_empty(), "Explore should have shelves");

        let sug = engine.get_search_suggestions("daft p".into()).unwrap();
        println!("Suggestions: {:?}", sug);
        assert!(!sug.is_empty(), "Suggestions should not be empty");

        let search_all = engine
            .search("daft punk instant crush".into(), SearchFilter::All)
            .unwrap();
        let total_all_items: usize = search_all.shelves.iter().map(|s| s.items.len()).sum();
        println!(
            "Search ALL shelves: {}, total items: {}",
            search_all.shelves.len(),
            total_all_items
        );
        assert!(
            total_all_items >= 10,
            "Unfiltered search should return >= 10 items, got {total_all_items}"
        );

        let search = engine.search("daft punk".into(), SearchFilter::Songs).unwrap();
        println!("Search song shelves: {}, first count: {}", search.shelves.len(), search.shelves[0].items.len());
        assert!(!search.shelves.is_empty());

        let album = engine.get_album("MPREb_K8qWMWVqXGi".into()).unwrap();
        println!("Album '{}' by '{}' tracks={}", album.title, album.artist_name, album.tracks.len());
        assert!(album.tracks.len() >= 10);

        let artist_id = album.artist_browse_id.clone().expect("album artist id");
        let artist = engine.get_artist(artist_id).unwrap();
        println!("Artist '{}' top_songs={} shelves={}", artist.name, artist.top_songs.len(), artist.shelves.len());
        assert!(!artist.top_songs.is_empty());

        // Playlist from Home if available
        if let Some(pl_card) = home
            .shelves
            .iter()
            .flat_map(|s| s.items.iter())
            .find(|c| c.browse_id.as_deref().map(|b| b.starts_with("VL")).unwrap_or(false))
        {
            let bid = pl_card.browse_id.clone().unwrap();
            let pl = engine.get_playlist(bid).unwrap();
            println!("Playlist '{}' tracks={}", pl.title, pl.tracks.len());
            assert!(!pl.tracks.is_empty());
        }

        let radio = engine.get_radio_queue("a5uQMwRMHcs".into()).unwrap();
        println!("Radio queue tracks: {}", radio.len());
        assert!(radio.len() >= 5);
        for tr in radio.iter().take(5) {
            assert!(
                tr.thumbnail_url.is_some(),
                "Radio track '{}' ({}) missing thumbnail_url",
                tr.title,
                tr.video_id
            );
        }
        println!("Radio first 5 thumbnails OK, sample={:?}", radio[0].thumbnail_url);

        let stream = engine.get_stream_info("a5uQMwRMHcs".into()).unwrap();
        println!(
            "Stream client={} mime={} bitrate={} dur={:?} len={:?} playback_url={}",
            stream.client_used,
            stream.mime_type,
            stream.bitrate,
            stream.duration_ms,
            stream.content_length,
            stream.playback_url.is_some()
        );
        assert!(stream.content_length.is_some(), "Stream should expose content_length");
        assert!(stream.playback_url.is_some(), "Stream should expose playback_url");

        let lyrics = engine
            .get_lyrics(
                "a5uQMwRMHcs".into(),
                "Instant Crush (feat. Julian Casablancas)".into(),
                "Daft Punk".into(),
                Some(338_000),
            )
            .unwrap();
        println!(
            "Lyrics source={} synced={} word_synced={} lines={}",
            lyrics.source,
            lyrics.is_synced,
            lyrics.is_word_synced,
            lyrics.lines.len()
        );
        assert!(!lyrics.lines.is_empty(), "Lyrics should have lines");

        for provider in ["paxsenix_apple", "lrcred", "kugou", "netease"] {
            let res = engine.get_lyrics_with_options(
                "a5uQMwRMHcs".into(),
                "Instant Crush (feat. Julian Casablancas)".into(),
                "Daft Punk".into(),
                Some(338_000),
                LyricsQueryOptions {
                    enabled_providers: vec![provider.into()],
                    paxsenix_api_key: None,
                    betterlyrics_api_url: None,
                    betterlyrics_api_key: None,
                    simpmusic_api_url: None,
                },
            );
            match res {
                Ok(r) => println!(
                    "  provider={provider} -> source='{}' synced={} word_synced={} lines={}",
                    r.source,
                    r.is_synced,
                    r.is_word_synced,
                    r.lines.len()
                ),
                Err(e) => println!("  provider={provider} -> ERR {e}"),
            }
        }

        // Verify bounded 512 KB chunk fetch via Rust reqwest client succeeds
        let chunk = engine
            .fetch_stream_chunk(stream.url.clone(), stream.user_agent.clone(), 0, 524_287)
            .unwrap();
        println!("Rust fetch_stream_chunk(0..=524287) bytes={}", chunk.len());
        assert_eq!(chunk.len(), 524_288);

        // Verify previously failing track wLY2wTVPGqQ mid-song seek succeeds via IOS_PRODUCER
        let seek_stream = engine.get_stream_info("wLY2wTVPGqQ".into()).unwrap();
        println!(
            "Seek test wLY2wTVPGqQ client={} mime={} len={:?}",
            seek_stream.client_used, seek_stream.mime_type, seek_stream.content_length
        );
        let mid_chunk = engine
            .fetch_stream_chunk(
                seek_stream.url.clone(),
                seek_stream.user_agent.clone(),
                2_500_000,
                3_024_287,
            )
            .unwrap();
        println!(
            "wLY2wTVPGqQ mid-song seek(2500000..=3024287) bytes={}",
            mid_chunk.len()
        );
        assert_eq!(mid_chunk.len(), 524_288);
    }

    #[test]
    fn test_auto_download_candidates_likes_and_most_played_only() {
        let engine = YtMusicEngine::new(":memory:".into(), "es".into(), "US".into()).unwrap();
        let mk = |id: &str| Track {
            video_id: id.to_string(),
            title: format!("Track {id}"),
            artists: vec![],
            artist_display: "Artist".to_string(),
            album_title: None,
            album_browse_id: None,
            duration_text: Some("3:00".to_string()),
            duration_ms: Some(180_000),
            thumbnail_url: None,
            is_explicit: false,
            is_video: false,
        };

        engine.toggle_like(mk("like_1")).unwrap();
        engine.toggle_like(mk("like_2")).unwrap();
        engine.record_play(mk("play_1")).unwrap();
        engine.record_play(mk("play_1")).unwrap();
        engine.record_play(mk("play_2")).unwrap();
        engine.record_play(mk("excluded_id")).unwrap();

        let candidates = engine
            .collect_auto_download_candidates(50, false, vec!["excluded_id".to_string()])
            .unwrap();
        let ids: std::collections::HashSet<String> =
            candidates.into_iter().map(|t| t.video_id).collect();
        assert_eq!(ids.len(), 4);
        assert!(ids.contains("like_1"));
        assert!(ids.contains("like_2"));
        assert!(ids.contains("play_1"));
        assert!(ids.contains("play_2"));
        assert!(!ids.contains("excluded_id"));
    }
}
