use serde::{Deserialize, Serialize};

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum YtMusicError {
    #[error("Network error: {0}")]
    Network(String),
    #[error("Parse error: {0}")]
    Parse(String),
    #[error("API error: {0}")]
    Api(String),
    #[error("Storage error: {0}")]
    Storage(String),
    #[error("Not found: {0}")]
    NotFound(String),
    #[error("Stream unavailable: {0}")]
    StreamUnavailable(String),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum ItemKind {
    Song,
    Video,
    Album,
    Artist,
    Playlist,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum SearchFilter {
    All,
    Songs,
    Videos,
    Albums,
    Artists,
    Playlists,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum RepeatMode {
    Off,
    All,
    One,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ArtistRef {
    pub name: String,
    pub browse_id: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct Track {
    pub video_id: String,
    pub title: String,
    pub artists: Vec<ArtistRef>,
    pub artist_display: String,
    pub album_title: Option<String>,
    pub album_browse_id: Option<String>,
    pub duration_text: Option<String>,
    pub duration_ms: Option<u64>,
    pub thumbnail_url: Option<String>,
    pub is_explicit: bool,
    #[serde(default)]
    pub is_video: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct BrowseCard {
    pub kind: ItemKind,
    pub title: String,
    pub subtitle: String,
    pub video_id: Option<String>,
    pub browse_id: Option<String>,
    pub playlist_id: Option<String>,
    pub thumbnail_url: Option<String>,
    pub duration_text: Option<String>,
    pub artist_browse_id: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct Shelf {
    pub title: String,
    pub items: Vec<BrowseCard>,
    pub is_list: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct HomePage {
    pub shelves: Vec<Shelf>,
    pub continuation: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SearchResult {
    pub query: String,
    pub shelves: Vec<Shelf>,
    pub continuation: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AlbumDetail {
    pub browse_id: String,
    pub playlist_id: Option<String>,
    pub title: String,
    pub artist_name: String,
    pub artist_browse_id: Option<String>,
    pub year: Option<String>,
    pub subtitle: String,
    pub thumbnail_url: Option<String>,
    pub tracks: Vec<Track>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ArtistDetail {
    pub browse_id: String,
    pub name: String,
    pub description: Option<String>,
    pub subscribers: Option<String>,
    pub thumbnail_url: Option<String>,
    pub top_songs: Vec<Track>,
    pub shelves: Vec<Shelf>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PlaylistDetail {
    pub browse_id: String,
    pub playlist_id: Option<String>,
    pub title: String,
    pub author: Option<String>,
    pub subtitle: String,
    pub thumbnail_url: Option<String>,
    pub tracks: Vec<Track>,
    pub is_local: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct StreamInfo {
    pub video_id: String,
    pub url: String,
    pub user_agent: String,
    pub mime_type: String,
    pub bitrate: u64,
    pub duration_ms: Option<u64>,
    pub content_length: Option<u64>,
    pub expires_at_epoch_sec: u64,
    pub client_used: String,
    pub playback_url: Option<String>,
    pub watchtime_url: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AccountInfo {
    pub signed_in: bool,
    pub name: Option<String>,
    pub handle: Option<String>,
    pub avatar_url: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LyricWord {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
    pub is_part: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LyricLine {
    pub time_ms: Option<u64>,
    pub end_ms: Option<u64>,
    pub text: String,
    pub words: Vec<LyricWord>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LyricsResult {
    pub lines: Vec<LyricLine>,
    pub is_synced: bool,
    pub is_word_synced: bool,
    pub source: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LyricsQueryOptions {
    pub enabled_providers: Vec<String>,
    pub paxsenix_api_key: Option<String>,
    pub betterlyrics_api_url: Option<String>,
    pub betterlyrics_api_key: Option<String>,
    pub simpmusic_api_url: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LyricsProviderCandidate {
    pub provider_id: String,
    pub provider_name: String,
    pub found: bool,
    pub requires_config: bool,
    pub error_reason: Option<String>,
    pub result: Option<LyricsResult>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum DownloadOrigin {
    Manual,
    Auto,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum DownloadStatus {
    Queued,
    Downloading,
    Completed,
    Failed,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct DownloadedTrack {
    pub track: Track,
    pub origin: DownloadOrigin,
    pub status: DownloadStatus,
    pub file_path: Option<String>,
    pub cover_path: Option<String>,
    pub mime_type: Option<String>,
    pub bitrate: u64,
    pub file_size_bytes: u64,
    pub downloaded_at: i64,
    pub animated_cover_path: Option<String>,
    pub has_lyrics: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AnimatedArtwork {
    pub square_video_url: Option<String>,
    pub tall_video_url: Option<String>,
    pub preview_url: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LocalPlaylist {
    pub id: i64,
    pub name: String,
    pub track_count: u32,
    pub cover_url: Option<String>,
    pub created_at: i64,
    pub is_downloads_playlist: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct QueueState {
    pub tracks: Vec<Track>,
    pub current_index: i32,
    pub shuffle: bool,
    pub repeat_mode: RepeatMode,
}
