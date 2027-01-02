use crate::models::{QueueState, RepeatMode, Track};
use parking_lot::RwLock;
use rand::Rng;

struct QueueInner {
    tracks: Vec<Track>,
    current_index: i32,
    shuffle: bool,
    repeat_mode: RepeatMode,
}

pub struct QueueManager {
    inner: RwLock<QueueInner>,
}

impl QueueManager {
    pub fn new() -> Self {
        Self {
            inner: RwLock::new(QueueInner {
                tracks: Vec::new(),
                current_index: -1,
                shuffle: false,
                repeat_mode: RepeatMode::Off,
            }),
        }
    }

    pub fn set_queue(&self, tracks: Vec<Track>, start_index: i32) -> QueueState {
        let mut q = self.inner.write();
        q.tracks = tracks;
        if q.tracks.is_empty() {
            q.current_index = -1;
        } else {
            q.current_index = start_index.clamp(0, (q.tracks.len() - 1) as i32);
        }
        snapshot(&q)
    }

    pub fn append_tracks(&self, tracks: Vec<Track>) -> QueueState {
        let mut q = self.inner.write();
        let mut existing: std::collections::HashSet<String> =
            q.tracks.iter().map(|t| t.video_id.clone()).collect();
        for t in tracks {
            if existing.insert(t.video_id.clone()) {
                q.tracks.push(t);
            }
        }
        if q.current_index < 0 && !q.tracks.is_empty() {
            q.current_index = 0;
        }
        snapshot(&q)
    }

    pub fn play_next(&self, track: Track) -> QueueState {
        let mut q = self.inner.write();
        if q.tracks.is_empty() {
            q.tracks.push(track);
            q.current_index = 0;
        } else {
            let insert_at = ((q.current_index + 1).max(0) as usize).min(q.tracks.len());
            q.tracks.insert(insert_at, track);
        }
        snapshot(&q)
    }

    pub fn remove_at(&self, index: i32) -> QueueState {
        let mut q = self.inner.write();
        if index < 0 || index as usize >= q.tracks.len() {
            return snapshot(&q);
        }
        q.tracks.remove(index as usize);
        if q.tracks.is_empty() {
            q.current_index = -1;
        } else if index < q.current_index {
            q.current_index -= 1;
        } else if q.current_index as usize >= q.tracks.len() {
            q.current_index = (q.tracks.len() - 1) as i32;
        }
        snapshot(&q)
    }

    pub fn move_track(&self, from: i32, to: i32) -> QueueState {
        let mut q = self.inner.write();
        let len = q.tracks.len() as i32;
        if from < 0 || to < 0 || from >= len || to >= len || from == to {
            return snapshot(&q);
        }
        let item = q.tracks.remove(from as usize);
        q.tracks.insert(to as usize, item);
        if q.current_index == from {
            q.current_index = to;
        } else if from < q.current_index && q.current_index <= to {
            q.current_index -= 1;
        } else if to <= q.current_index && q.current_index < from {
            q.current_index += 1;
        }
        snapshot(&q)
    }

    pub fn set_current_index(&self, index: i32) -> QueueState {
        let mut q = self.inner.write();
        if q.tracks.is_empty() {
            q.current_index = -1;
        } else {
            q.current_index = index.clamp(0, (q.tracks.len() - 1) as i32);
        }
        snapshot(&q)
    }

    pub fn next_index(&self) -> Option<i32> {
        let q = self.inner.read();
        if q.tracks.is_empty() {
            return None;
        }
        if q.repeat_mode == RepeatMode::One && q.current_index >= 0 {
            return Some(q.current_index);
        }
        if q.shuffle && q.tracks.len() > 1 {
            let mut rng = rand::thread_rng();
            let mut idx = rng.gen_range(0..q.tracks.len() as i32);
            if idx == q.current_index {
                idx = (idx + 1) % q.tracks.len() as i32;
            }
            return Some(idx);
        }
        let next = q.current_index + 1;
        if (next as usize) < q.tracks.len() {
            Some(next)
        } else if q.repeat_mode == RepeatMode::All {
            Some(0)
        } else {
            None
        }
    }

    pub fn prev_index(&self) -> Option<i32> {
        let q = self.inner.read();
        if q.tracks.is_empty() {
            return None;
        }
        if q.current_index > 0 {
            Some(q.current_index - 1)
        } else if q.repeat_mode == RepeatMode::All {
            Some((q.tracks.len() - 1) as i32)
        } else {
            Some(0)
        }
    }

    pub fn toggle_shuffle(&self) -> QueueState {
        let mut q = self.inner.write();
        q.shuffle = !q.shuffle;
        snapshot(&q)
    }

    pub fn cycle_repeat_mode(&self) -> QueueState {
        let mut q = self.inner.write();
        q.repeat_mode = match q.repeat_mode {
            RepeatMode::Off => RepeatMode::All,
            RepeatMode::All => RepeatMode::One,
            RepeatMode::One => RepeatMode::Off,
        };
        snapshot(&q)
    }

    pub fn get_state(&self) -> QueueState {
        snapshot(&self.inner.read())
    }
}

impl Default for QueueManager {
    fn default() -> Self {
        Self::new()
    }
}

fn snapshot(q: &QueueInner) -> QueueState {
    QueueState {
        tracks: q.tracks.clone(),
        current_index: q.current_index,
        shuffle: q.shuffle,
        repeat_mode: q.repeat_mode,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn mk(id: &str) -> Track {
        Track {
            video_id: id.to_string(),
            title: id.to_string(),
            artists: vec![],
            artist_display: "Artist".to_string(),
            album_title: None,
            album_browse_id: None,
            duration_text: None,
            duration_ms: None,
            thumbnail_url: None,
            is_explicit: false,
            is_video: false,
        }
    }

    #[test]
    fn test_queue_lifecycle() {
        let qm = QueueManager::new();
        let st = qm.set_queue(vec![mk("a"), mk("b"), mk("c")], 0);
        assert_eq!(st.current_index, 0);
        assert_eq!(qm.next_index(), Some(1));

        let st = qm.play_next(mk("x"));
        assert_eq!(st.tracks[1].video_id, "x");
        assert_eq!(st.tracks.len(), 4);

        let st = qm.move_track(3, 0); // c moved before a
        assert_eq!(st.tracks[0].video_id, "c");
        assert_eq!(st.current_index, 1); // a shifted right

        let st = qm.remove_at(0);
        assert_eq!(st.current_index, 0);
        assert_eq!(st.tracks.len(), 3);

        let st = qm.cycle_repeat_mode();
        assert_eq!(st.repeat_mode, RepeatMode::All);
        let st = qm.cycle_repeat_mode();
        assert_eq!(st.repeat_mode, RepeatMode::One);
        assert_eq!(qm.next_index(), Some(0));

        // Duplicate tracks inside the same batch must be deduplicated
        let st = qm.append_tracks(vec![mk("dup"), mk("dup"), mk("uniq")]);
        let dup_count = st.tracks.iter().filter(|t| t.video_id == "dup").count();
        assert_eq!(dup_count, 1);
        assert!(st.tracks.iter().any(|t| t.video_id == "uniq"));
    }
}
