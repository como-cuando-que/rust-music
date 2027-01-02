use crate::innertube::auth::AuthSession;
use crate::models::{
    AnimatedArtwork, ArtistRef, DownloadOrigin, DownloadStatus, DownloadedTrack, LocalPlaylist,
    LyricsResult, PlaylistDetail, Track, YtMusicError,
};
use parking_lot::Mutex;
use rusqlite::{params, Connection, OptionalExtension};
use std::time::{SystemTime, UNIX_EPOCH};

const DOWNLOADS_PLAYLIST_KIND: &str = "DOWNLOADS";
const DOWNLOADS_PLAYLIST_NAME: &str = "Descargas";
const ARTWORK_HIT_TTL_MS: i64 = 7 * 24 * 60 * 60 * 1000;
const ARTWORK_MISS_TTL_MS: i64 = 24 * 60 * 60 * 1000;
const STUDIO_HIT_TTL_MS: i64 = 30 * 24 * 60 * 60 * 1000;
const STUDIO_MISS_TTL_MS: i64 = 24 * 60 * 60 * 1000;

pub struct Storage {
    conn: Mutex<Connection>,
}

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn map_err(e: rusqlite::Error) -> YtMusicError {
    YtMusicError::Storage(e.to_string())
}

fn serialize_artists(artists: &[ArtistRef]) -> Option<String> {
    if artists.is_empty() {
        None
    } else {
        serde_json::to_string(artists).ok()
    }
}

fn deserialize_artists(
    artists_json: Option<String>,
    artist_display: &str,
    artist_browse_id: Option<String>,
) -> Vec<ArtistRef> {
    if let Some(json) = artists_json {
        if let Ok(parsed) = serde_json::from_str::<Vec<ArtistRef>>(&json) {
            if !parsed.is_empty() {
                return parsed;
            }
        }
    }
    if artist_display.is_empty() {
        vec![]
    } else {
        vec![ArtistRef {
            name: artist_display.to_string(),
            browse_id: artist_browse_id,
        }]
    }
}

fn origin_to_str(origin: DownloadOrigin) -> &'static str {
    match origin {
        DownloadOrigin::Manual => "MANUAL",
        DownloadOrigin::Auto => "AUTO",
    }
}

fn str_to_origin(s: &str) -> DownloadOrigin {
    match s {
        "AUTO" => DownloadOrigin::Auto,
        _ => DownloadOrigin::Manual,
    }
}

fn status_to_str(status: DownloadStatus) -> &'static str {
    match status {
        DownloadStatus::Queued => "QUEUED",
        DownloadStatus::Downloading => "DOWNLOADING",
        DownloadStatus::Completed => "COMPLETED",
        DownloadStatus::Failed => "FAILED",
    }
}

fn str_to_status(s: &str) -> DownloadStatus {
    match s {
        "DOWNLOADING" => DownloadStatus::Downloading,
        "COMPLETED" => DownloadStatus::Completed,
        "FAILED" => DownloadStatus::Failed,
        _ => DownloadStatus::Queued,
    }
}

fn column_exists(conn: &Connection, table: &str, column: &str) -> Result<bool, YtMusicError> {
    let mut stmt = conn
        .prepare(&format!("PRAGMA table_info({table})"))
        .map_err(map_err)?;
    let cols = stmt
        .query_map([], |r| r.get::<_, String>(1))
        .map_err(map_err)?
        .collect::<Result<Vec<_>, _>>()
        .map_err(map_err)?;
    Ok(cols.iter().any(|c| c == column))
}

fn ensure_column(conn: &Connection, table: &str, column: &str, sql_def: &str) -> Result<(), YtMusicError> {
    if !column_exists(conn, table, column)? {
        conn.execute(
            &format!("ALTER TABLE {table} ADD COLUMN {column} {sql_def}"),
            [],
        )
        .map_err(map_err)?;
    }
    Ok(())
}

fn row_to_track(row: &rusqlite::Row<'_>) -> rusqlite::Result<Track> {
    let video_id: String = row.get(0)?;
    let title: String = row.get(1)?;
    let artist_display: String = row.get(2)?;
    let artist_browse_id: Option<String> = row.get(3)?;
    let album_title: Option<String> = row.get(4)?;
    let album_browse_id: Option<String> = row.get(5)?;
    let duration_text: Option<String> = row.get(6)?;
    let duration_ms: Option<i64> = row.get(7)?;
    let thumbnail_url: Option<String> = row.get(8)?;
    let artists_json: Option<String> = row.get(9)?;
    let is_explicit_int: i64 = row.get(10)?;
    let is_video_int: i64 = row.get(11).unwrap_or(0);

    let artists = deserialize_artists(artists_json, &artist_display, artist_browse_id);

    Ok(Track {
        video_id,
        title,
        artists,
        artist_display,
        album_title,
        album_browse_id,
        duration_text,
        duration_ms: duration_ms.map(|v| v as u64),
        thumbnail_url,
        is_explicit: is_explicit_int != 0,
        is_video: is_video_int != 0,
    })
}

fn row_to_downloaded_track(row: &rusqlite::Row<'_>) -> rusqlite::Result<DownloadedTrack> {
    let track = row_to_track(row)?;
    let origin_str: String = row.get(12)?;
    let status_str: String = row.get(13)?;
    let file_path: Option<String> = row.get(14)?;
    let cover_path: Option<String> = row.get(15)?;
    let mime_type: Option<String> = row.get(16)?;
    let bitrate: i64 = row.get(17)?;
    let file_size_bytes: i64 = row.get(18)?;
    let downloaded_at: i64 = row.get(19)?;
    let animated_cover_path: Option<String> = row.get(20)?;
    let has_lyrics_int: i64 = row.get(21)?;

    Ok(DownloadedTrack {
        track,
        origin: str_to_origin(&origin_str),
        status: str_to_status(&status_str),
        file_path,
        cover_path,
        mime_type,
        bitrate: bitrate.max(0) as u64,
        file_size_bytes: file_size_bytes.max(0) as u64,
        downloaded_at,
        animated_cover_path,
        has_lyrics: has_lyrics_int != 0,
    })
}

fn ensure_downloads_playlist_locked(conn: &Connection) -> Result<LocalPlaylist, YtMusicError> {
    let existing: Option<LocalPlaylist> = conn
        .query_row(
            "SELECT p.id, p.name, p.created_at,
                    COUNT(t.video_id) AS cnt,
                    (SELECT pt.thumbnail_url FROM playlist_tracks pt
                     WHERE pt.playlist_id = p.id AND pt.thumbnail_url IS NOT NULL
                     ORDER BY pt.position ASC LIMIT 1) AS cover
             FROM local_playlists p
             LEFT JOIN playlist_tracks t ON t.playlist_id = p.id
             WHERE p.system_kind = ?1
             GROUP BY p.id
             LIMIT 1",
            params![DOWNLOADS_PLAYLIST_KIND],
            |r| {
                Ok(LocalPlaylist {
                    id: r.get(0)?,
                    name: r.get(1)?,
                    created_at: r.get(2)?,
                    track_count: r.get::<_, i64>(3)? as u32,
                    cover_url: r.get(4)?,
                    is_downloads_playlist: true,
                })
            },
        )
        .optional()
        .map_err(map_err)?;

    if let Some(pl) = existing {
        return Ok(pl);
    }

    let ts = now_ms();
    conn.execute(
        "INSERT INTO local_playlists (name, created_at, system_kind) VALUES (?1, ?2, ?3)",
        params![DOWNLOADS_PLAYLIST_NAME, ts, DOWNLOADS_PLAYLIST_KIND],
    )
    .map_err(map_err)?;
    let id = conn.last_insert_rowid();
    Ok(LocalPlaylist {
        id,
        name: DOWNLOADS_PLAYLIST_NAME.to_string(),
        track_count: 0,
        cover_url: None,
        created_at: ts,
        is_downloads_playlist: true,
    })
}

fn insert_track_into_playlist_locked(
    conn: &Connection,
    playlist_id: i64,
    track: &Track,
) -> Result<(), YtMusicError> {
    let next_pos: i64 = conn
        .query_row(
            "SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_tracks WHERE playlist_id = ?1",
            params![playlist_id],
            |r| r.get(0),
        )
        .map_err(map_err)?;
    let primary_artist_id = track
        .artists
        .first()
        .and_then(|a| a.browse_id.as_deref());
    let artists_json = serialize_artists(&track.artists);
    conn.execute(
        "INSERT OR IGNORE INTO playlist_tracks (
            playlist_id, video_id, position, title, artist_display, artist_browse_id,
            artists_json, album_title, album_browse_id, duration_text, duration_ms,
            thumbnail_url, is_explicit, is_video, added_at
        ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15)",
        params![
            playlist_id,
            track.video_id,
            next_pos,
            track.title,
            track.artist_display,
            primary_artist_id,
            artists_json,
            track.album_title,
            track.album_browse_id,
            track.duration_text,
            track.duration_ms.map(|v| v as i64),
            track.thumbnail_url,
            if track.is_explicit { 1i64 } else { 0i64 },
            if track.is_video { 1i64 } else { 0i64 },
            now_ms(),
        ],
    )
    .map_err(map_err)?;
    Ok(())
}

impl Storage {
    pub fn open(db_path: &str) -> Result<Self, YtMusicError> {
        let conn = if db_path == ":memory:" {
            Connection::open_in_memory().map_err(map_err)?
        } else {
            Connection::open(db_path).map_err(map_err)?
        };
        conn.execute_batch(
            "
            PRAGMA journal_mode = WAL;
            PRAGMA foreign_keys = ON;

            CREATE TABLE IF NOT EXISTS liked_tracks (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist_display TEXT NOT NULL DEFAULT '',
                artist_browse_id TEXT,
                artists_json TEXT,
                album_title TEXT,
                album_browse_id TEXT,
                duration_text TEXT,
                duration_ms INTEGER,
                thumbnail_url TEXT,
                is_explicit INTEGER NOT NULL DEFAULT 0,
                liked_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS play_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                video_id TEXT UNIQUE NOT NULL,
                title TEXT NOT NULL,
                artist_display TEXT NOT NULL DEFAULT '',
                artist_browse_id TEXT,
                artists_json TEXT,
                album_title TEXT,
                album_browse_id TEXT,
                duration_text TEXT,
                duration_ms INTEGER,
                thumbnail_url TEXT,
                is_explicit INTEGER NOT NULL DEFAULT 0,
                played_at INTEGER NOT NULL,
                play_count INTEGER NOT NULL DEFAULT 1
            );

            CREATE TABLE IF NOT EXISTS local_playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                system_kind TEXT
            );

            CREATE TABLE IF NOT EXISTS playlist_tracks (
                playlist_id INTEGER NOT NULL,
                video_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                title TEXT NOT NULL,
                artist_display TEXT NOT NULL DEFAULT '',
                artist_browse_id TEXT,
                artists_json TEXT,
                album_title TEXT,
                album_browse_id TEXT,
                duration_text TEXT,
                duration_ms INTEGER,
                thumbnail_url TEXT,
                is_explicit INTEGER NOT NULL DEFAULT 0,
                added_at INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, video_id),
                FOREIGN KEY(playlist_id) REFERENCES local_playlists(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS downloaded_tracks (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist_display TEXT NOT NULL DEFAULT '',
                artist_browse_id TEXT,
                artists_json TEXT,
                album_title TEXT,
                album_browse_id TEXT,
                duration_text TEXT,
                duration_ms INTEGER,
                thumbnail_url TEXT,
                is_explicit INTEGER NOT NULL DEFAULT 0,
                origin TEXT NOT NULL DEFAULT 'MANUAL',
                status TEXT NOT NULL DEFAULT 'QUEUED',
                file_path TEXT,
                cover_path TEXT,
                mime_type TEXT,
                bitrate INTEGER NOT NULL DEFAULT 0,
                file_size_bytes INTEGER NOT NULL DEFAULT 0,
                downloaded_at INTEGER NOT NULL,
                animated_cover_path TEXT,
                has_lyrics INTEGER NOT NULL DEFAULT 0
            );

            CREATE TABLE IF NOT EXISTS offline_lyrics (
                video_id TEXT PRIMARY KEY,
                lyrics_json TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS animated_artwork_cache (
                cache_key TEXT PRIMARY KEY,
                square_video_url TEXT,
                tall_video_url TEXT,
                preview_url TEXT,
                fetched_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS studio_track_map (
                source_video_id TEXT PRIMARY KEY,
                resolved_json TEXT,
                updated_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS search_history (
                query TEXT PRIMARY KEY,
                searched_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS auth_session (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                cookie TEXT NOT NULL,
                data_sync_id TEXT,
                visitor_data TEXT,
                account_name TEXT,
                account_handle TEXT,
                account_avatar TEXT,
                updated_at INTEGER NOT NULL
            );
            ",
        )
        .map_err(map_err)?;

        // Non-destructive migrations for databases created on v0.1-v0.5
        for tbl in ["liked_tracks", "play_history", "playlist_tracks"] {
            ensure_column(&conn, tbl, "artists_json", "TEXT")?;
            ensure_column(&conn, tbl, "is_explicit", "INTEGER NOT NULL DEFAULT 0")?;
            ensure_column(&conn, tbl, "is_video", "INTEGER NOT NULL DEFAULT 0")?;
        }
        ensure_column(&conn, "downloaded_tracks", "is_video", "INTEGER NOT NULL DEFAULT 0")?;
        ensure_column(&conn, "local_playlists", "system_kind", "TEXT")?;
        ensure_column(&conn, "downloaded_tracks", "animated_cover_path", "TEXT")?;
        ensure_column(&conn, "downloaded_tracks", "has_lyrics", "INTEGER NOT NULL DEFAULT 0")?;

        Ok(Self {
            conn: Mutex::new(conn),
        })
    }

    pub fn is_liked(&self, video_id: &str) -> Result<bool, YtMusicError> {
        let conn = self.conn.lock();
        let exists: Option<i64> = conn
            .query_row(
                "SELECT 1 FROM liked_tracks WHERE video_id = ?1",
                params![video_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(map_err)?;
        Ok(exists.is_some())
    }

    pub fn toggle_like(&self, track: &Track) -> Result<bool, YtMusicError> {
        let conn = self.conn.lock();
        let exists: Option<i64> = conn
            .query_row(
                "SELECT 1 FROM liked_tracks WHERE video_id = ?1",
                params![track.video_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(map_err)?;
        if exists.is_some() {
            conn.execute(
                "DELETE FROM liked_tracks WHERE video_id = ?1",
                params![track.video_id],
            )
            .map_err(map_err)?;
            Ok(false)
        } else {
            let primary_artist_id = track
                .artists
                .first()
                .and_then(|a| a.browse_id.as_deref());
            let artists_json = serialize_artists(&track.artists);
            conn.execute(
                "INSERT INTO liked_tracks (
                    video_id, title, artist_display, artist_browse_id, artists_json,
                    album_title, album_browse_id, duration_text, duration_ms,
                    thumbnail_url, is_explicit, is_video, liked_at
                ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)",
                params![
                    track.video_id,
                    track.title,
                    track.artist_display,
                    primary_artist_id,
                    artists_json,
                    track.album_title,
                    track.album_browse_id,
                    track.duration_text,
                    track.duration_ms.map(|v| v as i64),
                    track.thumbnail_url,
                    if track.is_explicit { 1i64 } else { 0i64 },
                    if track.is_video { 1i64 } else { 0i64 },
                    now_ms(),
                ],
            )
            .map_err(map_err)?;
            Ok(true)
        }
    }

    pub fn get_liked_tracks(&self) -> Result<Vec<Track>, YtMusicError> {
        let conn = self.conn.lock();
        let mut stmt = conn
            .prepare(
                "SELECT video_id, title, artist_display, artist_browse_id,
                        album_title, album_browse_id, duration_text, duration_ms,
                        thumbnail_url, artists_json, is_explicit, is_video
                 FROM liked_tracks ORDER BY liked_at DESC",
            )
            .map_err(map_err)?;
        let rows = stmt.query_map([], row_to_track).map_err(map_err)?;
        rows.collect::<Result<Vec<_>, _>>().map_err(map_err)
    }

    pub fn sync_remote_likes(&self, remote_tracks: &[Track]) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        let base_ts = now_ms() - 86_400_000;
        for (idx, track) in remote_tracks.iter().enumerate() {
            let primary_artist_id = track
                .artists
                .first()
                .and_then(|a| a.browse_id.as_deref());
            let artists_json = serialize_artists(&track.artists);
            conn.execute(
                "INSERT OR IGNORE INTO liked_tracks (
                    video_id, title, artist_display, artist_browse_id, artists_json,
                    album_title, album_browse_id, duration_text, duration_ms,
                    thumbnail_url, is_explicit, is_video, liked_at
                ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)",
                params![
                    track.video_id,
                    track.title,
                    track.artist_display,
                    primary_artist_id,
                    artists_json,
                    track.album_title,
                    track.album_browse_id,
                    track.duration_text,
                    track.duration_ms.map(|v| v as i64),
                    track.thumbnail_url,
                    if track.is_explicit { 1i64 } else { 0i64 },
                    if track.is_video { 1i64 } else { 0i64 },
                    base_ts - (idx as i64 * 1000),
                ],
            )
            .map_err(map_err)?;
        }
        Ok(())
    }

    pub fn record_play(&self, track: &Track) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        let primary_artist_id = track
            .artists
            .first()
            .and_then(|a| a.browse_id.as_deref());
        let artists_json = serialize_artists(&track.artists);
        conn.execute(
            "INSERT INTO play_history (
                video_id, title, artist_display, artist_browse_id, artists_json,
                album_title, album_browse_id, duration_text, duration_ms,
                thumbnail_url, is_explicit, is_video, played_at, play_count
            ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, 1)
            ON CONFLICT(video_id) DO UPDATE SET
                title = excluded.title,
                artist_display = excluded.artist_display,
                artist_browse_id = COALESCE(excluded.artist_browse_id, play_history.artist_browse_id),
                artists_json = COALESCE(excluded.artists_json, play_history.artists_json),
                album_title = COALESCE(excluded.album_title, play_history.album_title),
                album_browse_id = COALESCE(excluded.album_browse_id, play_history.album_browse_id),
                duration_text = COALESCE(excluded.duration_text, play_history.duration_text),
                duration_ms = COALESCE(excluded.duration_ms, play_history.duration_ms),
                thumbnail_url = COALESCE(excluded.thumbnail_url, play_history.thumbnail_url),
                is_explicit = MAX(play_history.is_explicit, excluded.is_explicit),
                is_video = excluded.is_video,
                played_at = excluded.played_at,
                play_count = play_history.play_count + 1",
            params![
                track.video_id,
                track.title,
                track.artist_display,
                primary_artist_id,
                artists_json,
                track.album_title,
                track.album_browse_id,
                track.duration_text,
                track.duration_ms.map(|v| v as i64),
                track.thumbnail_url,
                if track.is_explicit { 1i64 } else { 0i64 },
                if track.is_video { 1i64 } else { 0i64 },
                now_ms(),
            ],
        )
        .map_err(map_err)?;
        Ok(())
    }

    pub fn get_play_history(&self, limit: u32) -> Result<Vec<Track>, YtMusicError> {
        let conn = self.conn.lock();
        let mut stmt = conn
            .prepare(
                "SELECT video_id, title, artist_display, artist_browse_id,
                        album_title, album_browse_id, duration_text, duration_ms,
                        thumbnail_url, artists_json, is_explicit, is_video
                 FROM play_history ORDER BY played_at DESC LIMIT ?1",
            )
            .map_err(map_err)?;
        let rows = stmt
            .query_map(params![limit.max(1) as i64], row_to_track)
            .map_err(map_err)?;
        rows.collect::<Result<Vec<_>, _>>().map_err(map_err)
    }

    pub fn get_most_played_tracks(&self, limit: u32) -> Result<Vec<Track>, YtMusicError> {
        let conn = self.conn.lock();
        let mut stmt = conn
            .prepare(
                "SELECT video_id, title, artist_display, artist_browse_id,
                        album_title, album_browse_id, duration_text, duration_ms,
                        thumbnail_url, artists_json, is_explicit, is_video
                 FROM play_history
                 ORDER BY play_count DESC, played_at DESC
                 LIMIT ?1",
            )
            .map_err(map_err)?;
        let rows = stmt
            .query_map(params![limit.max(1) as i64], row_to_track)
            .map_err(map_err)?;
        rows.collect::<Result<Vec<_>, _>>().map_err(map_err)
    }

    pub fn clear_play_history(&self) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        conn.execute("DELETE FROM play_history", []).map_err(map_err)?;
        Ok(())
    }

    pub fn ensure_downloads_playlist(&self) -> Result<LocalPlaylist, YtMusicError> {
        let conn = self.conn.lock();
        ensure_downloads_playlist_locked(&conn)
    }

    pub fn get_downloads_playlist_id(&self) -> Result<Option<i64>, YtMusicError> {
        let conn = self.conn.lock();
        conn.query_row(
            "SELECT id FROM local_playlists WHERE system_kind = ?1 LIMIT 1",
            params![DOWNLOADS_PLAYLIST_KIND],
            |r| r.get(0),
        )
        .optional()
        .map_err(map_err)
    }

    pub fn create_playlist(&self, name: &str) -> Result<LocalPlaylist, YtMusicError> {
        let trimmed = name.trim();
        if trimmed.is_empty() {
            return Err(YtMusicError::Storage("Playlist name cannot be empty".into()));
        }
        let ts = now_ms();
        let conn = self.conn.lock();
        conn.execute(
            "INSERT INTO local_playlists (name, created_at, system_kind) VALUES (?1, ?2, NULL)",
            params![trimmed, ts],
        )
        .map_err(map_err)?;
        let id = conn.last_insert_rowid();
        Ok(LocalPlaylist {
            id,
            name: trimmed.to_string(),
            track_count: 0,
            cover_url: None,
            created_at: ts,
            is_downloads_playlist: false,
        })
    }

    pub fn rename_playlist(&self, id: i64, name: &str) -> Result<(), YtMusicError> {
        let trimmed = name.trim();
        if trimmed.is_empty() {
            return Err(YtMusicError::Storage("Playlist name cannot be empty".into()));
        }
        let conn = self.conn.lock();
        let changed = conn
            .execute(
                "UPDATE local_playlists SET name = ?1 WHERE id = ?2",
                params![trimmed, id],
            )
            .map_err(map_err)?;
        if changed == 0 {
            return Err(YtMusicError::NotFound(format!("Playlist {id} not found")));
        }
        Ok(())
    }

    pub fn delete_playlist(&self, id: i64) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        let kind: Option<String> = conn
            .query_row(
                "SELECT system_kind FROM local_playlists WHERE id = ?1",
                params![id],
                |r| r.get(0),
            )
            .optional()
            .map_err(map_err)?
            .flatten();
        if kind.as_deref() == Some(DOWNLOADS_PLAYLIST_KIND) {
            return Err(YtMusicError::Storage(
                "No se puede eliminar la playlist exclusiva de descargas".into(),
            ));
        }
        conn.execute("DELETE FROM local_playlists WHERE id = ?1", params![id])
            .map_err(map_err)?;
        Ok(())
    }

    pub fn list_playlists(&self) -> Result<Vec<LocalPlaylist>, YtMusicError> {
        let conn = self.conn.lock();
        let mut stmt = conn
            .prepare(
                "SELECT p.id, p.name, p.created_at,
                        COUNT(t.video_id) AS cnt,
                        (SELECT pt.thumbnail_url FROM playlist_tracks pt
                         WHERE pt.playlist_id = p.id AND pt.thumbnail_url IS NOT NULL
                         ORDER BY pt.position ASC LIMIT 1) AS cover,
                        (CASE WHEN p.system_kind = 'DOWNLOADS' THEN 1 ELSE 0 END) AS is_dl
                 FROM local_playlists p
                 LEFT JOIN playlist_tracks t ON t.playlist_id = p.id
                 GROUP BY p.id
                 ORDER BY is_dl DESC, p.created_at DESC",
            )
            .map_err(map_err)?;
        let rows = stmt
            .query_map([], |r| {
                Ok(LocalPlaylist {
                    id: r.get(0)?,
                    name: r.get(1)?,
                    created_at: r.get(2)?,
                    track_count: r.get::<_, i64>(3)? as u32,
                    cover_url: r.get(4)?,
                    is_downloads_playlist: r.get::<_, i64>(5)? != 0,
                })
            })
            .map_err(map_err)?;
        rows.collect::<Result<Vec<_>, _>>().map_err(map_err)
    }

    pub fn add_track_to_playlist(&self, playlist_id: i64, track: &Track) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        insert_track_into_playlist_locked(&conn, playlist_id, track)
    }

    pub fn remove_track_from_playlist(
        &self,
        playlist_id: i64,
        video_id: &str,
    ) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        conn.execute(
            "DELETE FROM playlist_tracks WHERE playlist_id = ?1 AND video_id = ?2",
            params![playlist_id, video_id],
        )
        .map_err(map_err)?;
        let is_dl: Option<String> = conn
            .query_row(
                "SELECT system_kind FROM local_playlists WHERE id = ?1",
                params![playlist_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(map_err)?
            .flatten();
        if is_dl.as_deref() == Some(DOWNLOADS_PLAYLIST_KIND) {
            conn.execute(
                "DELETE FROM downloaded_tracks WHERE video_id = ?1",
                params![video_id],
            )
            .map_err(map_err)?;
            conn.execute(
                "DELETE FROM offline_lyrics WHERE video_id = ?1",
                params![video_id],
            )
            .map_err(map_err)?;
        }
        Ok(())
    }

    pub fn get_local_playlist_detail(&self, playlist_id: i64) -> Result<PlaylistDetail, YtMusicError> {
        let conn = self.conn.lock();
        let (name, system_kind): (String, Option<String>) = conn
            .query_row(
                "SELECT name, system_kind FROM local_playlists WHERE id = ?1",
                params![playlist_id],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()
            .map_err(map_err)?
            .ok_or_else(|| YtMusicError::NotFound(format!("Playlist {playlist_id} not found")))?;

        let mut stmt = conn
            .prepare(
                "SELECT video_id, title, artist_display, artist_browse_id,
                        album_title, album_browse_id, duration_text, duration_ms,
                        thumbnail_url, artists_json, is_explicit, is_video
                 FROM playlist_tracks
                 WHERE playlist_id = ?1
                 ORDER BY position ASC",
            )
            .map_err(map_err)?;
        let rows = stmt
            .query_map(params![playlist_id], row_to_track)
            .map_err(map_err)?;
        let tracks = rows.collect::<Result<Vec<_>, _>>().map_err(map_err)?;
        let thumb = tracks.iter().find_map(|t| t.thumbnail_url.clone());
        let subtitle = if system_kind.as_deref() == Some(DOWNLOADS_PLAYLIST_KIND) {
            format!("{} canciones • Local exclusiva (sin conexión)", tracks.len())
        } else {
            format!("{} canciones • Local", tracks.len())
        };

        Ok(PlaylistDetail {
            browse_id: format!("local:{playlist_id}"),
            playlist_id: None,
            title: name,
            author: Some("Biblioteca local".to_string()),
            subtitle,
            thumbnail_url: thumb,
            tracks,
            is_local: true,
        })
    }

    // --- Offline Downloads & Exclusive Local Downloads Playlist ---

    pub fn register_download_track(
        &self,
        track: &Track,
        origin: DownloadOrigin,
    ) -> Result<DownloadedTrack, YtMusicError> {
        let conn = self.conn.lock();
        let dl_playlist = ensure_downloads_playlist_locked(&conn)?;

        let existing: Option<DownloadedTrack> = conn
            .query_row(
                "SELECT video_id, title, artist_display, artist_browse_id,
                        album_title, album_browse_id, duration_text, duration_ms,
                        thumbnail_url, artists_json, is_explicit, is_video,
                        origin, status, file_path, cover_path, mime_type,
                        bitrate, file_size_bytes, downloaded_at,
                        animated_cover_path, has_lyrics
                 FROM downloaded_tracks WHERE video_id = ?1",
                params![track.video_id],
                row_to_downloaded_track,
            )
            .optional()
            .map_err(map_err)?;

        if let Some(mut cur) = existing {
            let mut changed = false;
            if cur.origin == DownloadOrigin::Auto && origin == DownloadOrigin::Manual {
                cur.origin = DownloadOrigin::Manual;
                changed = true;
            }
            if cur.status == DownloadStatus::Failed {
                cur.status = DownloadStatus::Queued;
                changed = true;
            }
            if changed {
                conn.execute(
                    "UPDATE downloaded_tracks SET origin = ?1, status = ?2 WHERE video_id = ?3",
                    params![
                        origin_to_str(cur.origin),
                        status_to_str(cur.status),
                        track.video_id
                    ],
                )
                .map_err(map_err)?;
            }
            insert_track_into_playlist_locked(&conn, dl_playlist.id, track)?;
            return Ok(cur);
        }

        let primary_artist_id = track
            .artists
            .first()
            .and_then(|a| a.browse_id.as_deref());
        let artists_json = serialize_artists(&track.artists);
        let ts = now_ms();
        conn.execute(
            "INSERT INTO downloaded_tracks (
                video_id, title, artist_display, artist_browse_id, artists_json,
                album_title, album_browse_id, duration_text, duration_ms,
                thumbnail_url, is_explicit, is_video, origin, status,
                file_path, cover_path, mime_type, bitrate, file_size_bytes, downloaded_at,
                animated_cover_path, has_lyrics
            ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, 'QUEUED', NULL, NULL, NULL, 0, 0, ?14, NULL, 0)",
            params![
                track.video_id,
                track.title,
                track.artist_display,
                primary_artist_id,
                artists_json,
                track.album_title,
                track.album_browse_id,
                track.duration_text,
                track.duration_ms.map(|v| v as i64),
                track.thumbnail_url,
                if track.is_explicit { 1i64 } else { 0i64 },
                if track.is_video { 1i64 } else { 0i64 },
                origin_to_str(origin),
                ts,
            ],
        )
        .map_err(map_err)?;
        insert_track_into_playlist_locked(&conn, dl_playlist.id, track)?;

        Ok(DownloadedTrack {
            track: track.clone(),
            origin,
            status: DownloadStatus::Queued,
            file_path: None,
            cover_path: None,
            mime_type: None,
            bitrate: 0,
            file_size_bytes: 0,
            downloaded_at: ts,
            animated_cover_path: None,
            has_lyrics: false,
        })
    }

    #[allow(clippy::too_many_arguments)]
    pub fn update_download_status(
        &self,
        video_id: &str,
        status: DownloadStatus,
        file_path: Option<&str>,
        cover_path: Option<&str>,
        mime_type: Option<&str>,
        bitrate: u64,
        file_size_bytes: u64,
    ) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        let ts = now_ms();
        conn.execute(
            "UPDATE downloaded_tracks SET
                status = ?1,
                file_path = COALESCE(?2, file_path),
                cover_path = COALESCE(?3, cover_path),
                mime_type = COALESCE(?4, mime_type),
                bitrate = CASE WHEN ?5 > 0 THEN ?5 ELSE bitrate END,
                file_size_bytes = CASE WHEN ?6 > 0 THEN ?6 ELSE file_size_bytes END,
                downloaded_at = CASE WHEN ?1 = 'COMPLETED' THEN ?7 ELSE downloaded_at END
             WHERE video_id = ?8",
            params![
                status_to_str(status),
                file_path,
                cover_path,
                mime_type,
                bitrate as i64,
                file_size_bytes as i64,
                ts,
                video_id,
            ],
        )
        .map_err(map_err)?;
        Ok(())
    }

    pub fn update_download_extras(
        &self,
        video_id: &str,
        animated_cover_path: Option<&str>,
        has_lyrics: bool,
    ) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        conn.execute(
            "UPDATE downloaded_tracks SET
                animated_cover_path = COALESCE(?1, animated_cover_path),
                has_lyrics = MAX(has_lyrics, ?2)
             WHERE video_id = ?3",
            params![
                animated_cover_path,
                if has_lyrics { 1i64 } else { 0i64 },
                video_id,
            ],
        )
        .map_err(map_err)?;
        Ok(())
    }

    pub fn save_offline_lyrics(
        &self,
        video_id: &str,
        lyrics: &LyricsResult,
    ) -> Result<(), YtMusicError> {
        let json = serde_json::to_string(lyrics)
            .map_err(|e| YtMusicError::Storage(format!("Failed to serialize lyrics: {e}")))?;
        let conn = self.conn.lock();
        conn.execute(
            "INSERT INTO offline_lyrics (video_id, lyrics_json, updated_at)
             VALUES (?1, ?2, ?3)
             ON CONFLICT(video_id) DO UPDATE SET
                 lyrics_json = excluded.lyrics_json,
                 updated_at = excluded.updated_at",
            params![video_id, json, now_ms()],
        )
        .map_err(map_err)?;
        Ok(())
    }

    pub fn get_offline_lyrics(&self, video_id: &str) -> Result<Option<LyricsResult>, YtMusicError> {
        let conn = self.conn.lock();
        let raw: Option<String> = conn
            .query_row(
                "SELECT lyrics_json FROM offline_lyrics WHERE video_id = ?1",
                params![video_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(map_err)?;
        Ok(raw.and_then(|s| serde_json::from_str::<LyricsResult>(&s).ok()))
    }

    pub fn delete_offline_lyrics(&self, video_id: &str) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        conn.execute(
            "DELETE FROM offline_lyrics WHERE video_id = ?1",
            params![video_id],
        )
        .map_err(map_err)?;
        Ok(())
    }

    pub fn get_downloaded_track(&self, video_id: &str) -> Result<Option<DownloadedTrack>, YtMusicError> {
        let conn = self.conn.lock();
        conn.query_row(
            "SELECT video_id, title, artist_display, artist_browse_id,
                    album_title, album_browse_id, duration_text, duration_ms,
                    thumbnail_url, artists_json, is_explicit, is_video,
                    origin, status, file_path, cover_path, mime_type,
                    bitrate, file_size_bytes, downloaded_at,
                    animated_cover_path, has_lyrics
             FROM downloaded_tracks WHERE video_id = ?1",
            params![video_id],
            row_to_downloaded_track,
        )
        .optional()
        .map_err(map_err)
    }

    pub fn get_downloaded_tracks(&self) -> Result<Vec<DownloadedTrack>, YtMusicError> {
        let conn = self.conn.lock();
        let mut stmt = conn
            .prepare(
                "SELECT video_id, title, artist_display, artist_browse_id,
                        album_title, album_browse_id, duration_text, duration_ms,
                        thumbnail_url, artists_json, is_explicit, is_video,
                        origin, status, file_path, cover_path, mime_type,
                        bitrate, file_size_bytes, downloaded_at,
                        animated_cover_path, has_lyrics
                 FROM downloaded_tracks
                 ORDER BY downloaded_at DESC",
            )
            .map_err(map_err)?;
        let rows = stmt
            .query_map([], row_to_downloaded_track)
            .map_err(map_err)?;
        rows.collect::<Result<Vec<_>, _>>().map_err(map_err)
    }

    pub fn remove_downloaded_track(&self, video_id: &str) -> Result<Option<DownloadedTrack>, YtMusicError> {
        let conn = self.conn.lock();
        let existing: Option<DownloadedTrack> = conn
            .query_row(
                "SELECT video_id, title, artist_display, artist_browse_id,
                        album_title, album_browse_id, duration_text, duration_ms,
                        thumbnail_url, artists_json, is_explicit, is_video,
                        origin, status, file_path, cover_path, mime_type,
                        bitrate, file_size_bytes, downloaded_at,
                        animated_cover_path, has_lyrics
                 FROM downloaded_tracks WHERE video_id = ?1",
                params![video_id],
                row_to_downloaded_track,
            )
            .optional()
            .map_err(map_err)?;

        conn.execute(
            "DELETE FROM downloaded_tracks WHERE video_id = ?1",
            params![video_id],
        )
        .map_err(map_err)?;
        conn.execute(
            "DELETE FROM offline_lyrics WHERE video_id = ?1",
            params![video_id],
        )
        .map_err(map_err)?;

        if let Some(dl_id) = conn
            .query_row(
                "SELECT id FROM local_playlists WHERE system_kind = ?1 LIMIT 1",
                params![DOWNLOADS_PLAYLIST_KIND],
                |r| r.get::<_, i64>(0),
            )
            .optional()
            .map_err(map_err)?
        {
            conn.execute(
                "DELETE FROM playlist_tracks WHERE playlist_id = ?1 AND video_id = ?2",
                params![dl_id, video_id],
            )
            .map_err(map_err)?;
        }

        Ok(existing)
    }

    /// Computes how many additional auto-download tracks are needed to reach `target_limit`
    /// (enforced minimum of 50), counting both AUTO and MANUAL tracks inside the exclusive
    /// downloads playlist (excluding FAILED rows).
    pub fn compute_auto_download_deficit(&self, target_limit: u32) -> Result<u32, YtMusicError> {
        let limit = target_limit.max(50);
        let conn = self.conn.lock();
        let active_count: i64 = conn
            .query_row(
                "SELECT COUNT(*) FROM downloaded_tracks WHERE status != 'FAILED'",
                [],
                |r| r.get(0),
            )
            .map_err(map_err)?;
        Ok(limit.saturating_sub(active_count.max(0) as u32))
    }

    /// Deletes tracks from the exclusive downloads playlist for regeneration.
    /// When `include_manual` is false, MANUAL downloads remain intact.
    /// Returns the removed records so Android can delete their audio & cover files from disk.
    pub fn clear_downloads_for_regeneration(
        &self,
        include_manual: bool,
    ) -> Result<Vec<DownloadedTrack>, YtMusicError> {
        let conn = self.conn.lock();
        let query = if include_manual {
            "SELECT video_id, title, artist_display, artist_browse_id,
                    album_title, album_browse_id, duration_text, duration_ms,
                    thumbnail_url, artists_json, is_explicit, is_video,
                    origin, status, file_path, cover_path, mime_type,
                    bitrate, file_size_bytes, downloaded_at,
                    animated_cover_path, has_lyrics
             FROM downloaded_tracks"
        } else {
            "SELECT video_id, title, artist_display, artist_browse_id,
                    album_title, album_browse_id, duration_text, duration_ms,
                    thumbnail_url, artists_json, is_explicit, is_video,
                    origin, status, file_path, cover_path, mime_type,
                    bitrate, file_size_bytes, downloaded_at,
                    animated_cover_path, has_lyrics
             FROM downloaded_tracks WHERE origin = 'AUTO'"
        };

        let mut stmt = conn.prepare(query).map_err(map_err)?;
        let removed = stmt
            .query_map([], row_to_downloaded_track)
            .map_err(map_err)?
            .collect::<Result<Vec<_>, _>>()
            .map_err(map_err)?;
        drop(stmt);

        if include_manual {
            conn.execute("DELETE FROM downloaded_tracks", [])
                .map_err(map_err)?;
            conn.execute("DELETE FROM offline_lyrics", [])
                .map_err(map_err)?;
        } else {
            conn.execute("DELETE FROM downloaded_tracks WHERE origin = 'AUTO'", [])
                .map_err(map_err)?;
            for item in &removed {
                conn.execute(
                    "DELETE FROM offline_lyrics WHERE video_id = ?1",
                    params![item.track.video_id],
                )
                .map_err(map_err)?;
            }
        }

        if let Some(dl_id) = conn
            .query_row(
                "SELECT id FROM local_playlists WHERE system_kind = ?1 LIMIT 1",
                params![DOWNLOADS_PLAYLIST_KIND],
                |r| r.get::<_, i64>(0),
            )
            .optional()
            .map_err(map_err)?
        {
            if include_manual {
                conn.execute(
                    "DELETE FROM playlist_tracks WHERE playlist_id = ?1",
                    params![dl_id],
                )
                .map_err(map_err)?;
            } else {
                for item in &removed {
                    conn.execute(
                        "DELETE FROM playlist_tracks WHERE playlist_id = ?1 AND video_id = ?2",
                        params![dl_id, item.track.video_id],
                    )
                    .map_err(map_err)?;
                }
            }
        }

        Ok(removed)
    }

    // --- Studio Track Resolution SQLite Cache ---

    pub fn get_studio_track_cache(
        &self,
        source_video_id: &str,
    ) -> Result<Option<Option<Track>>, YtMusicError> {
        let conn = self.conn.lock();
        let row: Option<(Option<String>, i64)> = conn
            .query_row(
                "SELECT resolved_json, updated_at FROM studio_track_map WHERE source_video_id = ?1",
                params![source_video_id],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()
            .map_err(map_err)?;
        let Some((raw_json, updated_at)) = row else {
            return Ok(None);
        };
        let is_hit = raw_json.as_deref().map(|s| !s.is_empty()).unwrap_or(false);
        let ttl = if is_hit {
            STUDIO_HIT_TTL_MS
        } else {
            STUDIO_MISS_TTL_MS
        };
        if now_ms() - updated_at > ttl {
            return Ok(None);
        }
        if let Some(s) = raw_json.filter(|x| !x.is_empty()) {
            match serde_json::from_str::<Track>(&s) {
                Ok(tr) => Ok(Some(Some(tr))),
                Err(_) => Ok(None),
            }
        } else {
            Ok(Some(None))
        }
    }

    pub fn save_studio_track_cache(
        &self,
        source_video_id: &str,
        resolved: Option<&Track>,
    ) -> Result<(), YtMusicError> {
        let raw_json = match resolved {
            Some(tr) => Some(
                serde_json::to_string(tr)
                    .map_err(|e| YtMusicError::Storage(format!("Serialize studio track: {e}")))?,
            ),
            None => None,
        };
        let conn = self.conn.lock();
        conn.execute(
            "INSERT INTO studio_track_map (source_video_id, resolved_json, updated_at)
             VALUES (?1, ?2, ?3)
             ON CONFLICT(source_video_id) DO UPDATE SET
                 resolved_json = excluded.resolved_json,
                 updated_at = excluded.updated_at",
            params![source_video_id, raw_json, now_ms()],
        )
        .map_err(map_err)?;
        Ok(())
    }

    // --- Animated Artwork SQLite Cache ---

    /// Returns:
    /// - `Ok(None)` when missing or expired (caller should fetch from network)
    /// - `Ok(Some(None))` when cached negative hit (no animated cover available)
    /// - `Ok(Some(Some(artwork)))` when cached positive hit
    pub fn get_cached_animated_artwork(
        &self,
        cache_key: &str,
    ) -> Result<Option<Option<AnimatedArtwork>>, YtMusicError> {
        type ArtworkCacheRow = (Option<String>, Option<String>, Option<String>, i64);
        let conn = self.conn.lock();
        let row: Option<ArtworkCacheRow> = conn
            .query_row(
                "SELECT square_video_url, tall_video_url, preview_url, fetched_at
                 FROM animated_artwork_cache WHERE cache_key = ?1",
                params![cache_key],
                |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)),
            )
            .optional()
            .map_err(map_err)?;

        let Some((sq, tall, prev, fetched_at)) = row else {
            return Ok(None);
        };
        let is_hit = sq.is_some() || tall.is_some();
        let ttl = if is_hit {
            ARTWORK_HIT_TTL_MS
        } else {
            ARTWORK_MISS_TTL_MS
        };
        if now_ms() - fetched_at > ttl {
            return Ok(None);
        }
        if is_hit {
            Ok(Some(Some(AnimatedArtwork {
                square_video_url: sq,
                tall_video_url: tall,
                preview_url: prev,
            })))
        } else {
            Ok(Some(None))
        }
    }

    pub fn put_cached_animated_artwork(
        &self,
        cache_key: &str,
        artwork: Option<&AnimatedArtwork>,
    ) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        let sq = artwork.and_then(|a| a.square_video_url.as_deref());
        let tall = artwork.and_then(|a| a.tall_video_url.as_deref());
        let prev = artwork.and_then(|a| a.preview_url.as_deref());
        conn.execute(
            "INSERT INTO animated_artwork_cache (cache_key, square_video_url, tall_video_url, preview_url, fetched_at)
             VALUES (?1, ?2, ?3, ?4, ?5)
             ON CONFLICT(cache_key) DO UPDATE SET
                 square_video_url = excluded.square_video_url,
                 tall_video_url = excluded.tall_video_url,
                 preview_url = excluded.preview_url,
                 fetched_at = excluded.fetched_at",
            params![cache_key, sq, tall, prev, now_ms()],
        )
        .map_err(map_err)?;
        Ok(())
    }

    pub fn save_search_query(&self, query: &str) -> Result<(), YtMusicError> {
        let q = query.trim();
        if q.is_empty() {
            return Ok(());
        }
        let conn = self.conn.lock();
        conn.execute(
            "INSERT INTO search_history (query, searched_at) VALUES (?1, ?2)
             ON CONFLICT(query) DO UPDATE SET searched_at = excluded.searched_at",
            params![q, now_ms()],
        )
        .map_err(map_err)?;
        Ok(())
    }

    pub fn get_search_history(&self, limit: u32) -> Result<Vec<String>, YtMusicError> {
        let conn = self.conn.lock();
        let mut stmt = conn
            .prepare("SELECT query FROM search_history ORDER BY searched_at DESC LIMIT ?1")
            .map_err(map_err)?;
        let rows = stmt
            .query_map(params![limit.max(1) as i64], |r| r.get(0))
            .map_err(map_err)?;
        rows.collect::<Result<Vec<_>, _>>().map_err(map_err)
    }

    pub fn delete_search_query(&self, query: &str) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        conn.execute("DELETE FROM search_history WHERE query = ?1", params![query])
            .map_err(map_err)?;
        Ok(())
    }

    pub fn clear_search_history(&self) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        conn.execute("DELETE FROM search_history", []).map_err(map_err)?;
        Ok(())
    }

    pub fn save_auth_session(&self, auth: &AuthSession) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        conn.execute(
            "INSERT INTO auth_session (
                id, cookie, data_sync_id, visitor_data,
                account_name, account_handle, account_avatar, updated_at
            ) VALUES (1, ?1, ?2, ?3, ?4, ?5, ?6, ?7)
            ON CONFLICT(id) DO UPDATE SET
                cookie = excluded.cookie,
                data_sync_id = excluded.data_sync_id,
                visitor_data = excluded.visitor_data,
                account_name = excluded.account_name,
                account_handle = excluded.account_handle,
                account_avatar = excluded.account_avatar,
                updated_at = excluded.updated_at",
            params![
                auth.cookie,
                auth.data_sync_id,
                auth.visitor_data,
                auth.account_name,
                auth.account_handle,
                auth.account_avatar,
                now_ms(),
            ],
        )
        .map_err(map_err)?;
        Ok(())
    }

    pub fn load_auth_session(&self) -> Result<Option<AuthSession>, YtMusicError> {
        let conn = self.conn.lock();
        conn.query_row(
            "SELECT cookie, data_sync_id, visitor_data, account_name, account_handle, account_avatar
             FROM auth_session WHERE id = 1",
            [],
            |r| {
                Ok(AuthSession {
                    cookie: r.get(0)?,
                    data_sync_id: r.get(1)?,
                    visitor_data: r.get(2)?,
                    account_name: r.get(3)?,
                    account_handle: r.get(4)?,
                    account_avatar: r.get(5)?,
                })
            },
        )
        .optional()
        .map_err(map_err)
    }

    pub fn clear_auth_session(&self) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
        conn.execute("DELETE FROM auth_session", []).map_err(map_err)?;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_track(id: &str, title: &str) -> Track {
        Track {
            video_id: id.to_string(),
            title: title.to_string(),
            artists: vec![
                ArtistRef {
                    name: "Daft Punk".to_string(),
                    browse_id: Some("UCRr1xG_2WIDs18a6cIiCxeA".to_string()),
                },
                ArtistRef {
                    name: "Julian Casablancas".to_string(),
                    browse_id: Some("UC_julian".to_string()),
                },
            ],
            artist_display: "Daft Punk, Julian Casablancas".to_string(),
            album_title: Some("Random Access Memories".to_string()),
            album_browse_id: Some("MPREb_K8qWMWVqXGi".to_string()),
            duration_text: Some("5:38".to_string()),
            duration_ms: Some(338_000),
            thumbnail_url: Some("https://example.com/art.jpg".to_string()),
            is_explicit: true,
            is_video: false,
        }
    }

    #[test]
    fn test_likes_history_playlists_and_search_history() {
        let st = Storage::open(":memory:").unwrap();
        let t1 = sample_track("vid1", "Instant Crush");
        let t2 = sample_track("vid2", "Get Lucky");

        assert!(!st.is_liked("vid1").unwrap());
        assert!(st.toggle_like(&t1).unwrap());
        assert!(st.is_liked("vid1").unwrap());
        let liked = st.get_liked_tracks().unwrap();
        assert_eq!(liked.len(), 1);
        assert_eq!(liked[0].artists.len(), 2);
        assert_eq!(liked[0].artists[1].browse_id.as_deref(), Some("UC_julian"));
        assert!(liked[0].is_explicit);

        assert!(!st.toggle_like(&t1).unwrap());
        assert_eq!(st.get_liked_tracks().unwrap().len(), 0);

        st.record_play(&t1).unwrap();
        st.record_play(&t2).unwrap();
        st.record_play(&t1).unwrap();
        let hist = st.get_play_history(10).unwrap();
        assert_eq!(hist.len(), 2);
        assert_eq!(hist[0].video_id, "vid1");
        assert_eq!(hist[0].artists.len(), 2);
        assert!(hist[0].is_explicit);
        st.clear_play_history().unwrap();
        assert!(st.get_play_history(10).unwrap().is_empty());

        let pl = st.create_playlist("Favoritas").unwrap();
        assert!(!pl.is_downloads_playlist);
        st.add_track_to_playlist(pl.id, &t1).unwrap();
        st.add_track_to_playlist(pl.id, &t2).unwrap();
        st.add_track_to_playlist(pl.id, &t1).unwrap(); // duplicate ignored
        let detail = st.get_local_playlist_detail(pl.id).unwrap();
        assert_eq!(detail.tracks.len(), 2);
        assert_eq!(detail.tracks[0].video_id, "vid1");
        assert_eq!(detail.tracks[0].artists.len(), 2);
        assert!(detail.tracks[0].is_explicit);
        assert!(detail.is_local);

        st.remove_track_from_playlist(pl.id, "vid1").unwrap();
        let detail2 = st.get_local_playlist_detail(pl.id).unwrap();
        assert_eq!(detail2.tracks.len(), 1);

        st.rename_playlist(pl.id, "Mix 2026").unwrap();
        assert_eq!(st.list_playlists().unwrap()[0].name, "Mix 2026");

        st.delete_playlist(pl.id).unwrap();
        assert!(st.list_playlists().unwrap().is_empty());

        st.save_search_query("daft punk").unwrap();
        st.save_search_query("justice").unwrap();
        st.save_search_query("daft punk").unwrap();
        let sh = st.get_search_history(10).unwrap();
        assert_eq!(sh[0], "daft punk");
        assert_eq!(sh.len(), 2);
        st.delete_search_query("justice").unwrap();
        assert_eq!(st.get_search_history(10).unwrap().len(), 1);
    }

    #[test]
    fn test_downloads_exclusive_playlist_quota_scenario() {
        let st = Storage::open(":memory:").unwrap();

        // 0. Minimum limit guard (10 -> 50)
        assert_eq!(st.compute_auto_download_deficit(10).unwrap(), 50);

        // 1. Activate auto-download with limit 50 -> deficit 50
        let dl_pl = st.ensure_downloads_playlist().unwrap();
        assert!(dl_pl.is_downloads_playlist);
        assert!(st.delete_playlist(dl_pl.id).is_err());
        assert_eq!(st.compute_auto_download_deficit(50).unwrap(), 50);

        for i in 1..=50 {
            let t = sample_track(&format!("auto_{i}"), &format!("Auto {i}"));
            st.register_download_track(&t, DownloadOrigin::Auto).unwrap();
        }
        assert_eq!(st.get_local_playlist_detail(dl_pl.id).unwrap().tracks.len(), 50);
        assert_eq!(st.compute_auto_download_deficit(50).unwrap(), 0);

        // 2. User downloads 1 external track manually -> total 51 (nothing deleted)
        let m1 = sample_track("man_1", "Manual 1");
        st.register_download_track(&m1, DownloadOrigin::Manual).unwrap();
        assert_eq!(st.get_local_playlist_detail(dl_pl.id).unwrap().tracks.len(), 51);
        assert_eq!(st.compute_auto_download_deficit(50).unwrap(), 0);

        // 3. User raises limit to 100 -> deficit is 49
        assert_eq!(st.compute_auto_download_deficit(100).unwrap(), 49);
        for i in 51..=99 {
            let t = sample_track(&format!("auto_{i}"), &format!("Auto {i}"));
            st.register_download_track(&t, DownloadOrigin::Auto).unwrap();
        }
        assert_eq!(st.get_local_playlist_detail(dl_pl.id).unwrap().tracks.len(), 100);
        assert_eq!(st.compute_auto_download_deficit(100).unwrap(), 0);

        // 4. User downloads 2 more external tracks manually -> total 102
        st.register_download_track(&sample_track("man_2", "Manual 2"), DownloadOrigin::Manual).unwrap();
        st.register_download_track(&sample_track("man_3", "Manual 3"), DownloadOrigin::Manual).unwrap();
        assert_eq!(st.get_local_playlist_detail(dl_pl.id).unwrap().tracks.len(), 102);

        // 5. Promote an existing Auto track to Manual -> count stays 102
        let promoted = st
            .register_download_track(&sample_track("auto_1", "Auto 1"), DownloadOrigin::Manual)
            .unwrap();
        assert_eq!(promoted.origin, DownloadOrigin::Manual);
        assert_eq!(st.get_local_playlist_detail(dl_pl.id).unwrap().tracks.len(), 102);

        // 6. Regenerate KEEP_MANUAL (include_manual = false) -> 98 AUTO deleted, 4 MANUAL remain
        let removed_auto = st.clear_downloads_for_regeneration(false).unwrap();
        assert_eq!(removed_auto.len(), 98);
        assert_eq!(st.get_local_playlist_detail(dl_pl.id).unwrap().tracks.len(), 4);
        assert_eq!(st.compute_auto_download_deficit(100).unwrap(), 96);

        // 7. Regenerate WIPE_ALL (include_manual = true) -> 0 left, deficit 100
        let removed_all = st.clear_downloads_for_regeneration(true).unwrap();
        assert_eq!(removed_all.len(), 4);
        assert_eq!(st.get_local_playlist_detail(dl_pl.id).unwrap().tracks.len(), 0);
        assert_eq!(st.compute_auto_download_deficit(100).unwrap(), 100);
    }

    #[test]
    fn test_most_played_tracks_ordering() {
        let st = Storage::open(":memory:").unwrap();
        let t1 = sample_track("low_recent", "Low Recent");
        let t2 = sample_track("high_older", "High Older");
        let t3 = sample_track("mid_track", "Mid Track");

        st.record_play(&t2).unwrap();
        st.record_play(&t2).unwrap();
        st.record_play(&t2).unwrap();
        st.record_play(&t3).unwrap();
        st.record_play(&t3).unwrap();
        st.record_play(&t1).unwrap();

        let most = st.get_most_played_tracks(10).unwrap();
        assert_eq!(most.len(), 3);
        assert_eq!(most[0].video_id, "high_older");
        assert_eq!(most[1].video_id, "mid_track");
        assert_eq!(most[2].video_id, "low_recent");
    }

    #[test]
    fn test_offline_lyrics_and_download_extras_lifecycle() {
        use crate::models::LyricLine;

        let st = Storage::open(":memory:").unwrap();
        let t_auto = sample_track("vid_auto", "Auto Track");
        let t_manual = sample_track("vid_manual", "Manual Track");
        st.register_download_track(&t_auto, DownloadOrigin::Auto).unwrap();
        st.register_download_track(&t_manual, DownloadOrigin::Manual).unwrap();

        let sample_lyrics = LyricsResult {
            lines: vec![LyricLine {
                time_ms: Some(1000),
                end_ms: Some(3000),
                text: "Hello offline world".to_string(),
                words: vec![],
            }],
            is_synced: true,
            is_word_synced: false,
            source: "LRCLIB".to_string(),
        };
        st.save_offline_lyrics("vid_auto", &sample_lyrics).unwrap();
        st.save_offline_lyrics("vid_manual", &sample_lyrics).unwrap();
        st.update_download_extras("vid_auto", Some("/data/auto.mp4"), true).unwrap();
        st.update_download_extras("vid_manual", Some("/data/manual.mp4"), true).unwrap();

        let fetched = st.get_downloaded_track("vid_auto").unwrap().unwrap();
        assert_eq!(fetched.animated_cover_path.as_deref(), Some("/data/auto.mp4"));
        assert!(fetched.has_lyrics);
        assert_eq!(
            st.get_offline_lyrics("vid_auto").unwrap().unwrap().lines[0].text,
            "Hello offline world"
        );

        // Keep manual regeneration deletes auto lyrics, retains manual lyrics
        let removed_auto = st.clear_downloads_for_regeneration(false).unwrap();
        assert_eq!(removed_auto.len(), 1);
        assert!(st.get_offline_lyrics("vid_auto").unwrap().is_none());
        assert!(st.get_offline_lyrics("vid_manual").unwrap().is_some());

        // Manual removal deletes offline lyrics
        st.remove_downloaded_track("vid_manual").unwrap();
        assert!(st.get_offline_lyrics("vid_manual").unwrap().is_none());
    }

    #[test]
    fn test_studio_track_cache_and_is_video_persistence() {
        let st = Storage::open(":memory:").unwrap();
        let mut omv = sample_track("omv_99", "Song (Official Video)");
        omv.is_video = true;
        let studio = sample_track("atv_99", "Song");

        assert!(st.toggle_like(&omv).unwrap());
        let liked = st.get_liked_tracks().unwrap();
        assert!(liked[0].is_video);

        assert!(st.get_studio_track_cache("omv_99").unwrap().is_none());
        st.save_studio_track_cache("omv_99", Some(&studio)).unwrap();
        let hit = st.get_studio_track_cache("omv_99").unwrap().unwrap().unwrap();
        assert_eq!(hit.video_id, "atv_99");
        assert!(!hit.is_video);

        st.save_studio_track_cache("omv_miss", None).unwrap();
        let miss = st.get_studio_track_cache("omv_miss").unwrap();
        assert_eq!(miss, Some(None));
    }
}
