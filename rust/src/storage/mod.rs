use crate::innertube::auth::AuthSession;
use crate::models::{ArtistRef, LocalPlaylist, PlaylistDetail, Track, YtMusicError};
use parking_lot::Mutex;
use rusqlite::{params, Connection, OptionalExtension};
use std::time::{SystemTime, UNIX_EPOCH};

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

    let artists = if artist_display.is_empty() {
        vec![]
    } else {
        vec![ArtistRef {
            name: artist_display.clone(),
            browse_id: artist_browse_id,
        }]
    };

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
        is_explicit: false,
    })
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
                album_title TEXT,
                album_browse_id TEXT,
                duration_text TEXT,
                duration_ms INTEGER,
                thumbnail_url TEXT,
                liked_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS play_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                video_id TEXT UNIQUE NOT NULL,
                title TEXT NOT NULL,
                artist_display TEXT NOT NULL DEFAULT '',
                artist_browse_id TEXT,
                album_title TEXT,
                album_browse_id TEXT,
                duration_text TEXT,
                duration_ms INTEGER,
                thumbnail_url TEXT,
                played_at INTEGER NOT NULL,
                play_count INTEGER NOT NULL DEFAULT 1
            );

            CREATE TABLE IF NOT EXISTS local_playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS playlist_tracks (
                playlist_id INTEGER NOT NULL,
                video_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                title TEXT NOT NULL,
                artist_display TEXT NOT NULL DEFAULT '',
                artist_browse_id TEXT,
                album_title TEXT,
                album_browse_id TEXT,
                duration_text TEXT,
                duration_ms INTEGER,
                thumbnail_url TEXT,
                added_at INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, video_id),
                FOREIGN KEY(playlist_id) REFERENCES local_playlists(id) ON DELETE CASCADE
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
            conn.execute(
                "INSERT INTO liked_tracks (
                    video_id, title, artist_display, artist_browse_id,
                    album_title, album_browse_id, duration_text, duration_ms,
                    thumbnail_url, liked_at
                ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)",
                params![
                    track.video_id,
                    track.title,
                    track.artist_display,
                    primary_artist_id,
                    track.album_title,
                    track.album_browse_id,
                    track.duration_text,
                    track.duration_ms.map(|v| v as i64),
                    track.thumbnail_url,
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
                        album_title, album_browse_id, duration_text, duration_ms, thumbnail_url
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
            conn.execute(
                "INSERT OR IGNORE INTO liked_tracks (
                    video_id, title, artist_display, artist_browse_id,
                    album_title, album_browse_id, duration_text, duration_ms,
                    thumbnail_url, liked_at
                ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)",
                params![
                    track.video_id,
                    track.title,
                    track.artist_display,
                    primary_artist_id,
                    track.album_title,
                    track.album_browse_id,
                    track.duration_text,
                    track.duration_ms.map(|v| v as i64),
                    track.thumbnail_url,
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
        conn.execute(
            "INSERT INTO play_history (
                video_id, title, artist_display, artist_browse_id,
                album_title, album_browse_id, duration_text, duration_ms,
                thumbnail_url, played_at, play_count
            ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, 1)
            ON CONFLICT(video_id) DO UPDATE SET
                title = excluded.title,
                artist_display = excluded.artist_display,
                artist_browse_id = COALESCE(excluded.artist_browse_id, play_history.artist_browse_id),
                album_title = COALESCE(excluded.album_title, play_history.album_title),
                album_browse_id = COALESCE(excluded.album_browse_id, play_history.album_browse_id),
                duration_text = COALESCE(excluded.duration_text, play_history.duration_text),
                duration_ms = COALESCE(excluded.duration_ms, play_history.duration_ms),
                thumbnail_url = COALESCE(excluded.thumbnail_url, play_history.thumbnail_url),
                played_at = excluded.played_at,
                play_count = play_history.play_count + 1",
            params![
                track.video_id,
                track.title,
                track.artist_display,
                primary_artist_id,
                track.album_title,
                track.album_browse_id,
                track.duration_text,
                track.duration_ms.map(|v| v as i64),
                track.thumbnail_url,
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
                        album_title, album_browse_id, duration_text, duration_ms, thumbnail_url
                 FROM play_history ORDER BY played_at DESC LIMIT ?1",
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

    pub fn create_playlist(&self, name: &str) -> Result<LocalPlaylist, YtMusicError> {
        let trimmed = name.trim();
        if trimmed.is_empty() {
            return Err(YtMusicError::Storage("Playlist name cannot be empty".into()));
        }
        let ts = now_ms();
        let conn = self.conn.lock();
        conn.execute(
            "INSERT INTO local_playlists (name, created_at) VALUES (?1, ?2)",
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
                         ORDER BY pt.position ASC LIMIT 1) AS cover
                 FROM local_playlists p
                 LEFT JOIN playlist_tracks t ON t.playlist_id = p.id
                 GROUP BY p.id
                 ORDER BY p.created_at DESC",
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
                })
            })
            .map_err(map_err)?;
        rows.collect::<Result<Vec<_>, _>>().map_err(map_err)
    }

    pub fn add_track_to_playlist(&self, playlist_id: i64, track: &Track) -> Result<(), YtMusicError> {
        let conn = self.conn.lock();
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
        conn.execute(
            "INSERT OR IGNORE INTO playlist_tracks (
                playlist_id, video_id, position, title, artist_display, artist_browse_id,
                album_title, album_browse_id, duration_text, duration_ms, thumbnail_url, added_at
            ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12)",
            params![
                playlist_id,
                track.video_id,
                next_pos,
                track.title,
                track.artist_display,
                primary_artist_id,
                track.album_title,
                track.album_browse_id,
                track.duration_text,
                track.duration_ms.map(|v| v as i64),
                track.thumbnail_url,
                now_ms(),
            ],
        )
        .map_err(map_err)?;
        Ok(())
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
        Ok(())
    }

    pub fn get_local_playlist_detail(&self, playlist_id: i64) -> Result<PlaylistDetail, YtMusicError> {
        let conn = self.conn.lock();
        let name: String = conn
            .query_row(
                "SELECT name FROM local_playlists WHERE id = ?1",
                params![playlist_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(map_err)?
            .ok_or_else(|| YtMusicError::NotFound(format!("Playlist {playlist_id} not found")))?;

        let mut stmt = conn
            .prepare(
                "SELECT video_id, title, artist_display, artist_browse_id,
                        album_title, album_browse_id, duration_text, duration_ms, thumbnail_url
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
        let subtitle = format!("{} canciones • Local", tracks.len());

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
            artists: vec![ArtistRef {
                name: "Daft Punk".to_string(),
                browse_id: Some("UCRr1xG_2WIDs18a6cIiCxeA".to_string()),
            }],
            artist_display: "Daft Punk".to_string(),
            album_title: Some("Random Access Memories".to_string()),
            album_browse_id: Some("MPREb_K8qWMWVqXGi".to_string()),
            duration_text: Some("5:38".to_string()),
            duration_ms: Some(338_000),
            thumbnail_url: Some("https://example.com/art.jpg".to_string()),
            is_explicit: false,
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
        assert_eq!(st.get_liked_tracks().unwrap().len(), 1);
        assert!(!st.toggle_like(&t1).unwrap());
        assert_eq!(st.get_liked_tracks().unwrap().len(), 0);

        st.record_play(&t1).unwrap();
        st.record_play(&t2).unwrap();
        st.record_play(&t1).unwrap();
        let hist = st.get_play_history(10).unwrap();
        assert_eq!(hist.len(), 2);
        assert_eq!(hist[0].video_id, "vid1");
        st.clear_play_history().unwrap();
        assert!(st.get_play_history(10).unwrap().is_empty());

        let pl = st.create_playlist("Favoritas").unwrap();
        st.add_track_to_playlist(pl.id, &t1).unwrap();
        st.add_track_to_playlist(pl.id, &t2).unwrap();
        st.add_track_to_playlist(pl.id, &t1).unwrap(); // duplicate ignored
        let detail = st.get_local_playlist_detail(pl.id).unwrap();
        assert_eq!(detail.tracks.len(), 2);
        assert_eq!(detail.tracks[0].video_id, "vid1");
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
}
