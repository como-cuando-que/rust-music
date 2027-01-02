use crate::models::{
    AccountInfo, AlbumDetail, ArtistDetail, ArtistRef, BrowseCard, HomePage, ItemKind,
    PlaylistDetail, SearchResult, Shelf, Track,
};
use serde_json::Value;

pub fn join_runs(val: &Value) -> String {
    if let Some(s) = val.get("simpleText").and_then(|v| v.as_str()) {
        return s.to_string();
    }
    if let Some(runs) = val.get("runs").and_then(|v| v.as_array()) {
        return runs
            .iter()
            .filter_map(|r| r.get("text").and_then(|t| t.as_str()))
            .collect::<String>();
    }
    String::new()
}

pub fn normalize_thumb_url(raw: &str) -> String {
    let mut url = if raw.starts_with("//") {
        format!("https:{raw}")
    } else {
        raw.to_string()
    };
    if url.contains("googleusercontent.com") || url.contains("ggpht.com") {
        if let Some(eq_idx) = url.rfind('=') {
            let suffix = &url[eq_idx + 1..];
            let is_avatar_url = url.contains("googleusercontent.com/a/")
                || url.contains("ggpht.com/a/")
                || (suffix.starts_with('s') && suffix.contains("-c"));
            if is_avatar_url {
                url.truncate(eq_idx);
                url.push_str("=s256-c");
            } else if (suffix.starts_with('w') && suffix.contains("-h"))
                || suffix.starts_with('s')
            {
                url.truncate(eq_idx);
                url.push_str("=w544-h544-l90-rj");
            }
        }
    }
    url
}

pub fn best_thumbnail(val: &Value) -> Option<String> {
    let candidates = [
        val.pointer("/thumbnail/musicThumbnailRenderer/thumbnail/thumbnails"),
        val.pointer("/thumbnailRenderer/musicThumbnailRenderer/thumbnail/thumbnails"),
        val.pointer("/thumbnail/croppedSquareThumbnailRenderer/thumbnail/thumbnails"),
        val.pointer("/thumbnail/thumbnails"),
        val.pointer("/thumbnails"),
    ];
    for c in candidates.into_iter().flatten() {
        if let Some(arr) = c.as_array() {
            let best = arr
                .iter()
                .filter_map(|t| {
                    let u = t.get("url")?.as_str()?;
                    let w = t.get("width").and_then(|v| v.as_u64()).unwrap_or(0);
                    Some((w, u))
                })
                .max_by_key(|(w, _)| *w)
                .map(|(_, u)| normalize_thumb_url(u));
            if best.is_some() {
                return best;
            }
        }
    }
    None
}

pub fn parse_duration_ms(text: &str) -> Option<u64> {
    let clean = text.trim();
    if clean.is_empty() {
        return None;
    }
    let parts: Vec<&str> = clean.split(':').collect();
    if parts.len() < 2 || parts.len() > 3 {
        return None;
    }
    let mut total_secs: u64 = 0;
    for p in parts {
        let n: u64 = p.trim().parse().ok()?;
        total_secs = total_secs * 60 + n;
    }
    Some(total_secs * 1000)
}

fn looks_like_duration(s: &str) -> bool {
    let t = s.trim();
    if !t.contains(':') || t.len() > 9 {
        return false;
    }
    t.chars().all(|c| c.is_ascii_digit() || c == ':')
}

fn looks_like_year(s: &str) -> bool {
    let t = s.trim();
    t.len() == 4 && t.chars().all(|c| c.is_ascii_digit())
}

fn page_type_to_kind(page_type: &str) -> Option<ItemKind> {
    match page_type {
        "MUSIC_PAGE_TYPE_ALBUM" | "MUSIC_PAGE_TYPE_AUDIOBOOK" => Some(ItemKind::Album),
        "MUSIC_PAGE_TYPE_ARTIST" | "MUSIC_PAGE_TYPE_USER_CHANNEL" => Some(ItemKind::Artist),
        "MUSIC_PAGE_TYPE_PLAYLIST" => Some(ItemKind::Playlist),
        "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE"
        | "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE" => None,
        "" => Some(ItemKind::Playlist),
        _ => None,
    }
}

fn is_non_music_subtitle(subtitle: &str) -> bool {
    let lower = subtitle.trim().to_lowercase();
    lower.starts_with("episodio")
        || lower.starts_with("episode")
        || lower.starts_with("podcast")
        || lower.starts_with("perfil")
        || lower.starts_with("profile")
}

fn is_non_music_shelf_title(title: &str) -> bool {
    let lower = title.trim().to_lowercase();
    lower == "episodios"
        || lower == "episodes"
        || lower == "podcasts"
        || lower == "perfiles"
        || lower == "profiles"
}

fn has_explicit_badge(item: &Value) -> bool {
    item.get("badges")
        .and_then(|v| v.as_array())
        .map(|arr| {
            arr.iter().any(|b| {
                b.pointer("/musicInlineBadgeRenderer/icon/iconType")
                    .and_then(|v| v.as_str())
                    == Some("MUSIC_EXPLICIT_BADGE")
            })
        })
        .unwrap_or(false)
}

fn extract_artists_and_meta(runs: &[Value]) -> (Vec<ArtistRef>, Option<String>, Option<String>, Option<String>) {
    let mut artists: Vec<ArtistRef> = Vec::new();
    let mut album_title: Option<String> = None;
    let mut album_browse_id: Option<String> = None;
    let mut duration_text: Option<String> = None;

    for r in runs {
        let text = match r.get("text").and_then(|v| v.as_str()) {
            Some(t) => t.trim(),
            None => continue,
        };
        if text.is_empty() || text == "•" || text == "," || text == "&" || text == "y" {
            continue;
        }
        if looks_like_duration(text) {
            duration_text = Some(text.to_string());
            continue;
        }
        if let Some(ep) = r.pointer("/navigationEndpoint/browseEndpoint") {
            let bid = ep.get("browseId").and_then(|v| v.as_str()).map(|s| s.to_string());
            let pt = ep
                .pointer("/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
                .and_then(|v| v.as_str())
                .unwrap_or("");
            if pt == "MUSIC_PAGE_TYPE_ARTIST" || pt == "MUSIC_PAGE_TYPE_USER_CHANNEL" {
                artists.push(ArtistRef {
                    name: text.to_string(),
                    browse_id: bid,
                });
            } else if pt == "MUSIC_PAGE_TYPE_ALBUM" {
                album_title = Some(text.to_string());
                album_browse_id = bid;
            }
        }
    }

    // Fallback: if no artist had a browseEndpoint, take the first non-type segment
    if artists.is_empty() {
        let joined = runs
            .iter()
            .filter_map(|r| r.get("text").and_then(|v| v.as_str()))
            .collect::<String>();
        let skip = [
            "canción", "song", "vídeo", "video", "álbum", "album", "ep", "sencillo",
            "single", "lista", "playlist", "artista", "artist", "perfil", "profile",
        ];
        for seg in joined.split('•').map(|s| s.trim()) {
            let lower = seg.to_lowercase();
            if seg.is_empty()
                || skip.contains(&lower.as_str())
                || looks_like_duration(seg)
                || looks_like_year(seg)
                || lower.contains("reproduccion")
                || lower.contains("views")
                || lower.contains("plays")
            {
                continue;
            }
            artists.push(ArtistRef {
                name: seg.to_string(),
                browse_id: None,
            });
            break;
        }
    }

    (artists, album_title, album_browse_id, duration_text)
}

fn parse_two_row_item(item: &Value) -> Option<BrowseCard> {
    let title = join_runs(item.get("title")?);
    if title.is_empty() {
        return None;
    }
    let subtitle = item.get("subtitle").map(join_runs).unwrap_or_default();
    let thumbnail_url = best_thumbnail(item);

    let nav = item.get("navigationEndpoint");
    let browse_ep = nav.and_then(|n| n.get("browseEndpoint"));
    let watch_ep = nav.and_then(|n| n.get("watchEndpoint"));

    let (kind, video_id, browse_id, playlist_id) = if let Some(b) = browse_ep {
        let bid = b.get("browseId").and_then(|v| v.as_str()).map(|s| s.to_string());
        let pt = b
            .pointer("/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
            .and_then(|v| v.as_str())
            .unwrap_or("");
        if is_non_music_subtitle(&subtitle) && pt != "MUSIC_PAGE_TYPE_ARTIST" {
            return None;
        }
        let kind = page_type_to_kind(pt)?;
        let pid = item
            .pointer("/thumbnailOverlay/musicItemThumbnailOverlayRenderer/content/musicPlayButtonRenderer/playNavigationEndpoint/watchPlaylistEndpoint/playlistId")
            .and_then(|v| v.as_str())
            .map(|s| s.to_string());
        (kind, None, bid, pid)
    } else {
        let w = watch_ep?;
        if is_non_music_subtitle(&subtitle) {
            return None;
        }
        let vid = w.get("videoId").and_then(|v| v.as_str()).map(|s| s.to_string());
        let pid = w.get("playlistId").and_then(|v| v.as_str()).map(|s| s.to_string());
        let vtype = w
            .pointer("/watchEndpointMusicSupportedConfigs/watchEndpointMusicConfig/musicVideoType")
            .and_then(|v| v.as_str())
            .unwrap_or("");
        let k = if vtype.contains("OMV") || vtype.contains("UGC") {
            ItemKind::Video
        } else {
            ItemKind::Song
        };
        (k, vid, None, pid)
    };

    let artist_browse_id = item
        .pointer("/subtitle/runs")
        .and_then(|v| v.as_array())
        .and_then(|runs| {
            runs.iter().find_map(|r| {
                let pt = r
                    .pointer("/navigationEndpoint/browseEndpoint/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
                    .and_then(|v| v.as_str())?;
                if pt == "MUSIC_PAGE_TYPE_ARTIST" {
                    r.pointer("/navigationEndpoint/browseEndpoint/browseId")
                        .and_then(|v| v.as_str())
                        .map(|s| s.to_string())
                } else {
                    None
                }
            })
        });

    Some(BrowseCard {
        kind,
        title,
        subtitle,
        video_id,
        browse_id,
        playlist_id,
        thumbnail_url,
        duration_text: None,
        artist_browse_id,
    })
}

fn parse_responsive_list_card(item: &Value) -> Option<BrowseCard> {
    let cols = item.get("flexColumns").and_then(|v| v.as_array())?;
    let col0 = cols.first()?.get("musicResponsiveListItemFlexColumnRenderer")?.get("text")?;
    let title = join_runs(col0);
    if title.is_empty() {
        return None;
    }

    let col1_text = cols
        .get(1)
        .and_then(|c| c.get("musicResponsiveListItemFlexColumnRenderer"))
        .and_then(|r| r.get("text"));
    let subtitle = col1_text.map(join_runs).unwrap_or_default();

    let video_id = item
        .pointer("/playlistItemData/videoId")
        .and_then(|v| v.as_str())
        .or_else(|| {
            col0.pointer("/runs/0/navigationEndpoint/watchEndpoint/videoId")
                .and_then(|v| v.as_str())
        })
        .or_else(|| {
            item.pointer("/overlay/musicItemThumbnailOverlayRenderer/content/musicPlayButtonRenderer/playNavigationEndpoint/watchEndpoint/videoId")
                .and_then(|v| v.as_str())
        })
        .map(|s| s.to_string());

    let browse_ep = item
        .pointer("/navigationEndpoint/browseEndpoint")
        .or_else(|| col0.pointer("/runs/0/navigationEndpoint/browseEndpoint"));

    let browse_id = browse_ep
        .and_then(|b| b.get("browseId"))
        .and_then(|v| v.as_str())
        .map(|s| s.to_string());

    let page_type = browse_ep
        .and_then(|b| b.pointer("/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType"))
        .and_then(|v| v.as_str())
        .unwrap_or("");

    let playlist_id = item
        .pointer("/overlay/musicItemThumbnailOverlayRenderer/content/musicPlayButtonRenderer/playNavigationEndpoint/watchPlaylistEndpoint/playlistId")
        .or_else(|| col0.pointer("/runs/0/navigationEndpoint/watchEndpoint/playlistId"))
        .and_then(|v| v.as_str())
        .map(|s| s.to_string());

    let vtype = col0
        .pointer("/runs/0/navigationEndpoint/watchEndpoint/watchEndpointMusicSupportedConfigs/watchEndpointMusicConfig/musicVideoType")
        .or_else(|| {
            item.pointer("/overlay/musicItemThumbnailOverlayRenderer/content/musicPlayButtonRenderer/playNavigationEndpoint/watchEndpoint/watchEndpointMusicSupportedConfigs/watchEndpointMusicConfig/musicVideoType")
        })
        .and_then(|v| v.as_str())
        .unwrap_or("");

    let kind = if video_id.is_some() {
        if is_non_music_subtitle(&subtitle) {
            return None;
        }
        let lower_sub = subtitle.to_lowercase();
        if vtype.contains("OMV")
            || vtype.contains("UGC")
            || lower_sub.starts_with("vídeo")
            || lower_sub.starts_with("video")
        {
            ItemKind::Video
        } else {
            ItemKind::Song
        }
    } else if browse_id.is_some() {
        if is_non_music_subtitle(&subtitle) && page_type != "MUSIC_PAGE_TYPE_ARTIST" {
            return None;
        }
        page_type_to_kind(page_type)?
    } else {
        return None;
    };

    let fixed_dur = item
        .pointer("/fixedColumns/0/musicResponsiveListItemFixedColumnRenderer/text")
        .map(join_runs)
        .filter(|s| looks_like_duration(s));

    let duration_text = fixed_dur.or_else(|| {
        col1_text
            .and_then(|t| t.get("runs"))
            .and_then(|r| r.as_array())
            .and_then(|arr| {
                arr.iter()
                    .filter_map(|r| r.get("text").and_then(|v| v.as_str()))
                    .find(|s| looks_like_duration(s))
                    .map(|s| s.trim().to_string())
            })
    });

    let artist_browse_id = col1_text
        .and_then(|t| t.get("runs"))
        .and_then(|v| v.as_array())
        .and_then(|runs| {
            runs.iter().find_map(|r| {
                let pt = r
                    .pointer("/navigationEndpoint/browseEndpoint/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
                    .and_then(|v| v.as_str())?;
                if pt == "MUSIC_PAGE_TYPE_ARTIST" {
                    r.pointer("/navigationEndpoint/browseEndpoint/browseId")
                        .and_then(|v| v.as_str())
                        .map(|s| s.to_string())
                } else {
                    None
                }
            })
        });

    Some(BrowseCard {
        kind,
        title,
        subtitle,
        video_id,
        browse_id,
        playlist_id,
        thumbnail_url: best_thumbnail(item),
        duration_text,
        artist_browse_id,
    })
}

fn parse_responsive_track(
    item: &Value,
    fallback_artist: Option<(&str, Option<&str>)>,
    fallback_album: Option<(&str, Option<&str>)>,
    fallback_thumb: Option<&str>,
) -> Option<Track> {
    let cols = item.get("flexColumns").and_then(|v| v.as_array())?;
    let col0 = cols.first()?.get("musicResponsiveListItemFlexColumnRenderer")?.get("text")?;
    let title = join_runs(col0);
    if title.is_empty() {
        return None;
    }

    let video_id = item
        .pointer("/playlistItemData/videoId")
        .and_then(|v| v.as_str())
        .or_else(|| {
            col0.pointer("/runs/0/navigationEndpoint/watchEndpoint/videoId")
                .and_then(|v| v.as_str())
        })
        .or_else(|| {
            item.pointer("/overlay/musicItemThumbnailOverlayRenderer/content/musicPlayButtonRenderer/playNavigationEndpoint/watchEndpoint/videoId")
                .and_then(|v| v.as_str())
        })?
        .to_string();

    let col1_runs = cols
        .get(1)
        .and_then(|c| c.pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs"))
        .and_then(|v| v.as_array())
        .map(|v| v.as_slice())
        .unwrap_or(&[]);

    let (mut artists, mut album_title, mut album_browse_id, mut duration_text) =
        extract_artists_and_meta(col1_runs);

    // Album pages sometimes put the album link in col2 or omit it altogether
    if album_title.is_none() {
        if let Some(col2_runs) = cols
            .get(2)
            .and_then(|c| c.pointer("/musicResponsiveListItemFlexColumnRenderer/text/runs"))
            .and_then(|v| v.as_array())
        {
            for r in col2_runs {
                let pt = r
                    .pointer("/navigationEndpoint/browseEndpoint/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
                    .and_then(|v| v.as_str());
                if pt == Some("MUSIC_PAGE_TYPE_ALBUM") {
                    album_title = r.get("text").and_then(|v| v.as_str()).map(|s| s.to_string());
                    album_browse_id = r
                        .pointer("/navigationEndpoint/browseEndpoint/browseId")
                        .and_then(|v| v.as_str())
                        .map(|s| s.to_string());
                    break;
                }
            }
        }
    }

    if let Some(fixed) = item
        .pointer("/fixedColumns/0/musicResponsiveListItemFixedColumnRenderer/text")
        .map(join_runs)
    {
        if looks_like_duration(&fixed) {
            duration_text = Some(fixed.trim().to_string());
        }
    }

    if artists.is_empty() {
        if let Some((fa, fbid)) = fallback_artist {
            if !fa.is_empty() {
                artists.push(ArtistRef {
                    name: fa.to_string(),
                    browse_id: fbid.map(|s| s.to_string()),
                });
            }
        }
    }
    if album_title.is_none() {
        if let Some((fa, fbid)) = fallback_album {
            album_title = Some(fa.to_string());
            album_browse_id = fbid.map(|s| s.to_string());
        }
    }

    let artist_display = artists
        .iter()
        .map(|a| a.name.as_str())
        .collect::<Vec<_>>()
        .join(", ");

    let vtype = col0
        .pointer("/runs/0/navigationEndpoint/watchEndpoint/watchEndpointMusicSupportedConfigs/watchEndpointMusicConfig/musicVideoType")
        .or_else(|| {
            item.pointer("/overlay/musicItemThumbnailOverlayRenderer/content/musicPlayButtonRenderer/playNavigationEndpoint/watchEndpoint/watchEndpointMusicSupportedConfigs/watchEndpointMusicConfig/musicVideoType")
        })
        .or_else(|| {
            item.pointer("/navigationEndpoint/watchEndpoint/watchEndpointMusicSupportedConfigs/watchEndpointMusicConfig/musicVideoType")
        })
        .and_then(|v| v.as_str())
        .unwrap_or("");
    let is_video = vtype.contains("OMV") || vtype.contains("UGC");

    let duration_ms = duration_text.as_deref().and_then(parse_duration_ms);
    let thumbnail_url = best_thumbnail(item).or_else(|| fallback_thumb.map(|s| s.to_string()));

    Some(Track {
        video_id,
        title,
        artists,
        artist_display,
        album_title,
        album_browse_id,
        duration_text,
        duration_ms,
        thumbnail_url,
        is_explicit: has_explicit_badge(item),
        is_video,
    })
}

fn parse_section_list(sections: &[Value]) -> Vec<Shelf> {
    let mut shelves = Vec::new();
    let mut loose_items: Vec<BrowseCard> = Vec::new();

    let flush_loose = |loose: &mut Vec<BrowseCard>, out: &mut Vec<Shelf>| {
        if !loose.is_empty() {
            let items = std::mem::take(loose);
            out.push(Shelf {
                title: "Resultados".to_string(),
                items,
                is_list: true,
            });
        }
    };

    for sec in sections {
        if let Some(item_sec) = sec.get("itemSectionRenderer") {
            let contents = item_sec
                .get("contents")
                .and_then(|v| v.as_array())
                .map(|v| v.as_slice())
                .unwrap_or(&[]);
            for c in contents {
                if let Some(it) = c.get("musicResponsiveListItemRenderer") {
                    if let Some(card) = parse_responsive_list_card(it) {
                        loose_items.push(card);
                    }
                } else if let Some(it) = c.get("musicTwoRowItemRenderer") {
                    if let Some(card) = parse_two_row_item(it) {
                        loose_items.push(card);
                    }
                } else if c.get("musicShelfRenderer").is_some()
                    || c.get("musicCarouselShelfRenderer").is_some()
                    || c.get("gridRenderer").is_some()
                {
                    flush_loose(&mut loose_items, &mut shelves);
                    shelves.extend(parse_section_list(std::slice::from_ref(c)));
                }
            }
        } else if let Some(carousel) = sec.get("musicCarouselShelfRenderer") {
            flush_loose(&mut loose_items, &mut shelves);
            let title = carousel
                .pointer("/header/musicCarouselShelfBasicHeaderRenderer/title")
                .map(join_runs)
                .unwrap_or_default();
            let contents = carousel
                .get("contents")
                .and_then(|v| v.as_array())
                .map(|v| v.as_slice())
                .unwrap_or(&[]);
            let mut items = Vec::new();
            let mut is_list = false;
            for c in contents {
                if let Some(it) = c.get("musicTwoRowItemRenderer") {
                    if let Some(card) = parse_two_row_item(it) {
                        items.push(card);
                    }
                } else if let Some(it) = c.get("musicResponsiveListItemRenderer") {
                    is_list = true;
                    if let Some(card) = parse_responsive_list_card(it) {
                        items.push(card);
                    }
                }
            }
            if !items.is_empty() {
                shelves.push(Shelf {
                    title,
                    items,
                    is_list,
                });
            }
        } else if let Some(ms) = sec.get("musicShelfRenderer") {
            flush_loose(&mut loose_items, &mut shelves);
            let title = ms.get("title").map(join_runs).unwrap_or_default();
            if is_non_music_shelf_title(&title) {
                continue;
            }
            let contents = ms
                .get("contents")
                .and_then(|v| v.as_array())
                .map(|v| v.as_slice())
                .unwrap_or(&[]);
            let mut items = Vec::new();
            for c in contents {
                if let Some(it) = c.get("musicResponsiveListItemRenderer") {
                    if let Some(card) = parse_responsive_list_card(it) {
                        items.push(card);
                    }
                } else if let Some(it) = c.get("musicTwoRowItemRenderer") {
                    if let Some(card) = parse_two_row_item(it) {
                        items.push(card);
                    }
                }
            }
            if !items.is_empty() {
                shelves.push(Shelf {
                    title,
                    items,
                    is_list: true,
                });
            }
        } else if let Some(grid) = sec.get("gridRenderer") {
            flush_loose(&mut loose_items, &mut shelves);
            let title = grid
                .pointer("/header/gridHeaderRenderer/title")
                .map(join_runs)
                .unwrap_or_default();
            let contents = grid
                .get("items")
                .and_then(|v| v.as_array())
                .map(|v| v.as_slice())
                .unwrap_or(&[]);
            let mut items = Vec::new();
            for c in contents {
                if let Some(it) = c.get("musicTwoRowItemRenderer") {
                    if let Some(card) = parse_two_row_item(it) {
                        items.push(card);
                    }
                }
            }
            if !items.is_empty() {
                shelves.push(Shelf {
                    title,
                    items,
                    is_list: false,
                });
            }
        } else if let Some(card_shelf) = sec.get("musicCardShelfRenderer") {
            flush_loose(&mut loose_items, &mut shelves);
            let mut items = Vec::new();
            if let Some(card) = parse_music_card_shelf(card_shelf) {
                items.push(card);
            }
            if let Some(sub_contents) = card_shelf.get("contents").and_then(|v| v.as_array()) {
                for sc in sub_contents {
                    if let Some(it) = sc.get("musicResponsiveListItemRenderer") {
                        if let Some(card) = parse_responsive_list_card(it) {
                            items.push(card);
                        }
                    }
                }
            }
            if !items.is_empty() {
                let title = card_shelf
                    .pointer("/header/musicCardShelfHeaderBasicRenderer/title")
                    .map(join_runs)
                    .filter(|s| !s.is_empty())
                    .unwrap_or_else(|| "Resultado principal".to_string());
                shelves.push(Shelf {
                    title,
                    items,
                    is_list: true,
                });
            }
        }
    }
    flush_loose(&mut loose_items, &mut shelves);
    shelves
}

fn parse_music_card_shelf(card: &Value) -> Option<BrowseCard> {
    let title_val = card.get("title")?;
    let title = join_runs(title_val);
    if title.is_empty() {
        return None;
    }
    let subtitle_val = card.get("subtitle");
    let subtitle = subtitle_val.map(join_runs).unwrap_or_default();
    if is_non_music_subtitle(&subtitle) {
        return None;
    }
    let thumbnail_url = best_thumbnail(card);

    let nav = title_val
        .pointer("/runs/0/navigationEndpoint")
        .or_else(|| card.get("onTap"));

    let browse_ep = nav.and_then(|n| n.get("browseEndpoint"));
    let watch_ep = nav.and_then(|n| n.get("watchEndpoint"));

    let button_playlist_id = card
        .get("buttons")
        .and_then(|v| v.as_array())
        .and_then(|arr| {
            arr.iter().find_map(|b| {
                b.pointer("/buttonRenderer/command/watchPlaylistEndpoint/playlistId")
                    .or_else(|| b.pointer("/musicPlayButtonRenderer/playNavigationEndpoint/watchPlaylistEndpoint/playlistId"))
                    .and_then(|v| v.as_str())
                    .map(|s| s.to_string())
            })
        });

    let (kind, video_id, browse_id, playlist_id) = if let Some(b) = browse_ep {
        let bid = b.get("browseId").and_then(|v| v.as_str()).map(|s| s.to_string());
        let pt = b
            .pointer("/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
            .and_then(|v| v.as_str())
            .unwrap_or("");
        let kind = page_type_to_kind(pt)?;
        (kind, None, bid, button_playlist_id)
    } else {
        let w = watch_ep?;
        let vid = w.get("videoId").and_then(|v| v.as_str()).map(|s| s.to_string());
        let pid = w
            .get("playlistId")
            .and_then(|v| v.as_str())
            .map(|s| s.to_string())
            .or(button_playlist_id);
        let vtype = w
            .pointer("/watchEndpointMusicSupportedConfigs/watchEndpointMusicConfig/musicVideoType")
            .and_then(|v| v.as_str())
            .unwrap_or("");
        let lower_sub = subtitle.to_lowercase();
        let kind = if vtype.contains("OMV")
            || vtype.contains("UGC")
            || lower_sub.starts_with("vídeo")
            || lower_sub.starts_with("video")
        {
            ItemKind::Video
        } else {
            ItemKind::Song
        };
        (kind, vid, None, pid)
    };

    let subtitle_runs = subtitle_val
        .and_then(|t| t.get("runs"))
        .and_then(|v| v.as_array());

    let duration_text = subtitle_runs.and_then(|arr| {
        arr.iter()
            .filter_map(|r| r.get("text").and_then(|v| v.as_str()))
            .find(|s| looks_like_duration(s))
            .map(|s| s.trim().to_string())
    });

    let artist_browse_id = subtitle_runs.and_then(|runs| {
        runs.iter().find_map(|r| {
            let pt = r
                .pointer("/navigationEndpoint/browseEndpoint/browseEndpointContextSupportedConfigs/browseEndpointContextMusicConfig/pageType")
                .and_then(|v| v.as_str())?;
            if pt == "MUSIC_PAGE_TYPE_ARTIST" || pt == "MUSIC_PAGE_TYPE_USER_CHANNEL" {
                r.pointer("/navigationEndpoint/browseEndpoint/browseId")
                    .and_then(|v| v.as_str())
                    .map(|s| s.to_string())
            } else {
                None
            }
        })
    });

    Some(BrowseCard {
        kind,
        title,
        subtitle,
        video_id,
        browse_id,
        playlist_id,
        thumbnail_url,
        duration_text,
        artist_browse_id,
    })
}

fn extract_continuation(section_list: &Value) -> Option<String> {
    section_list
        .pointer("/continuations/0/nextContinuationData/continuation")
        .and_then(|v| v.as_str())
        .map(|s| s.to_string())
}

pub fn parse_home_or_explore(json: &Value) -> HomePage {
    let section_list = json
        .pointer("/continuationContents/sectionListContinuation")
        .or_else(|| json.pointer("/contents/singleColumnBrowseResultsRenderer/tabs/0/tabRenderer/content/sectionListRenderer"));

    let Some(sl) = section_list else {
        return HomePage {
            shelves: vec![],
            continuation: None,
        };
    };

    let contents = sl
        .get("contents")
        .and_then(|v| v.as_array())
        .map(|v| v.as_slice())
        .unwrap_or(&[]);

    HomePage {
        shelves: parse_section_list(contents),
        continuation: extract_continuation(sl),
    }
}

pub fn parse_search(json: &Value, query: &str) -> SearchResult {
    // Filtered search pagination returns continuationContents.musicShelfContinuation
    if let Some(msc) = json.pointer("/continuationContents/musicShelfContinuation") {
        let contents = msc
            .get("contents")
            .and_then(|v| v.as_array())
            .map(|v| v.as_slice())
            .unwrap_or(&[]);
        let mut items = Vec::new();
        for c in contents {
            if let Some(it) = c.get("musicResponsiveListItemRenderer") {
                if let Some(card) = parse_responsive_list_card(it) {
                    items.push(card);
                }
            } else if let Some(it) = c.get("musicTwoRowItemRenderer") {
                if let Some(card) = parse_two_row_item(it) {
                    items.push(card);
                }
            }
        }
        let shelves = if items.is_empty() {
            vec![]
        } else {
            vec![Shelf {
                title: String::new(),
                items,
                is_list: true,
            }]
        };
        return SearchResult {
            query: query.to_string(),
            shelves,
            continuation: extract_continuation(msc),
        };
    }

    let section_list = json
        .pointer("/continuationContents/sectionListContinuation")
        .or_else(|| json.pointer("/contents/tabbedSearchResultsRenderer/tabs/0/tabRenderer/content/sectionListRenderer"));

    let Some(sl) = section_list else {
        return SearchResult {
            query: query.to_string(),
            shelves: vec![],
            continuation: None,
        };
    };

    let contents = sl
        .get("contents")
        .and_then(|v| v.as_array())
        .map(|v| v.as_slice())
        .unwrap_or(&[]);

    let shelf_continuation = contents.iter().find_map(|sec| {
        sec.get("musicShelfRenderer").and_then(extract_continuation)
    });

    let mut shelves = parse_section_list(contents);
    if !query.trim().is_empty() {
        for shelf in &mut shelves {
            if !is_top_result_shelf_title(&shelf.title) && shelf.items.len() > 1 {
                rank_cards_for_query(&mut shelf.items, query);
            }
        }
    }

    SearchResult {
        query: query.to_string(),
        shelves,
        continuation: extract_continuation(sl).or(shelf_continuation),
    }
}

fn is_top_result_shelf_title(title: &str) -> bool {
    let lower = title.trim().to_lowercase();
    lower.contains("resultado principal") || lower.contains("top result") || lower.contains("mejor resultado")
}

pub fn normalize_for_match(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut prev_space = true;
    for ch in input.chars() {
        let folded = match ch {
            'á' | 'à' | 'ä' | 'â' | 'ã' | 'Á' | 'À' | 'Ä' | 'Â' | 'Ã' => 'a',
            'é' | 'è' | 'ë' | 'ê' | 'É' | 'È' | 'Ë' | 'Ê' => 'e',
            'í' | 'ì' | 'ï' | 'î' | 'Í' | 'Ì' | 'Ï' | 'Î' => 'i',
            'ó' | 'ò' | 'ö' | 'ô' | 'õ' | 'Ó' | 'Ò' | 'Ö' | 'Ô' | 'Õ' => 'o',
            'ú' | 'ù' | 'ü' | 'û' | 'Ú' | 'Ù' | 'Ü' | 'Û' => 'u',
            'ñ' | 'Ñ' => 'n',
            'ç' | 'Ç' => 'c',
            c if c.is_alphanumeric() => c.to_lowercase().next().unwrap_or(c),
            _ => ' ',
        };
        if folded == ' ' {
            if !prev_space {
                out.push(' ');
                prev_space = true;
            }
        } else {
            out.push(folded);
            prev_space = false;
        }
    }
    if out.ends_with(' ') {
        out.pop();
    }
    out
}

pub fn score_card_relevance(card: &BrowseCard, norm_query: &str, query_tokens: &[&str], original_idx: usize) -> i32 {
    if norm_query.is_empty() {
        return -(original_idx as i32);
    }
    let norm_title = normalize_for_match(&card.title);
    let norm_sub = normalize_for_match(&card.subtitle);
    let combined = format!("{norm_title} {norm_sub}");

    let mut score: i32 = (60 - (original_idx as i32 * 4)).max(0);

    if norm_title == norm_query {
        score += 110;
    } else if norm_title.starts_with(norm_query) {
        score += 75;
    } else if norm_title.contains(norm_query) {
        score += 50;
    }

    if norm_sub.contains(norm_query) {
        score += 45;
    }

    if !query_tokens.is_empty() {
        let mut matched_in_title = 0usize;
        let mut matched_anywhere = 0usize;
        for &tok in query_tokens {
            if norm_title.split_whitespace().any(|w| w == tok || w.starts_with(tok)) {
                matched_in_title += 1;
                matched_anywhere += 1;
            } else if combined.split_whitespace().any(|w| w == tok || w.starts_with(tok)) {
                matched_anywhere += 1;
            }
        }
        score += ((matched_anywhere * 90) / query_tokens.len()) as i32;
        score += ((matched_in_title * 35) / query_tokens.len()) as i32;
        if matched_anywhere == query_tokens.len() {
            score += 40;
        }
    }

    if card.kind == ItemKind::Song {
        score += 18;
    }

    const NOISE_TERMS: &[&str] = &[
        "karaoke",
        "tribute",
        "tributo",
        "ringtone",
        "8d audio",
        "sped up",
        "slowed",
        "nightcore",
        "made famous by",
        "instrumental version",
    ];
    for &noise in NOISE_TERMS {
        if !norm_query.contains(noise) && (norm_title.contains(noise) || norm_sub.contains(noise)) {
            score -= 95;
        }
    }
    for &soft_noise in &["cover", "live", "en vivo", "remix"] {
        if !norm_query.contains(soft_noise) && norm_title.contains(soft_noise) {
            score -= 28;
        }
    }

    score
}

pub fn rank_cards_for_query(cards: &mut [BrowseCard], query: &str) {
    let norm_q = normalize_for_match(query);
    if norm_q.is_empty() || cards.len() <= 1 {
        return;
    }
    let q_tokens: Vec<&str> = norm_q.split_whitespace().filter(|t| !t.is_empty()).collect();
    let mut scored: Vec<(i32, usize, BrowseCard)> = cards
        .iter()
        .cloned()
        .enumerate()
        .map(|(idx, c)| {
            let s = score_card_relevance(&c, &norm_q, &q_tokens, idx);
            (s, idx, c)
        })
        .collect();
    scored.sort_by(|a, b| b.0.cmp(&a.0).then_with(|| a.1.cmp(&b.1)));
    for (dst, (_, _, card)) in cards.iter_mut().zip(scored) {
        *dst = card;
    }
}

fn card_dedup_key(card: &BrowseCard) -> String {
    if let Some(ref vid) = card.video_id {
        if !vid.is_empty() {
            return format!("v:{vid}");
        }
    }
    if let Some(ref bid) = card.browse_id {
        if !bid.is_empty() {
            return format!("b:{bid}");
        }
    }
    format!("k:{:?}:{}", card.kind, card.title.trim().to_lowercase())
}

pub fn merge_and_organize_all_search(
    mut all_res: SearchResult,
    songs_res: Option<SearchResult>,
    query: &str,
) -> SearchResult {
    let norm_q = normalize_for_match(query);
    let q_tokens: Vec<&str> = norm_q.split_whitespace().filter(|t| !t.is_empty()).collect();

    let mut top_shelf: Option<Shelf> = None;
    let mut songs_shelf: Option<Shelf> = None;
    let mut artists_shelf: Option<Shelf> = None;
    let mut albums_shelf: Option<Shelf> = None;
    let mut videos_shelf: Option<Shelf> = None;
    let mut playlists_shelf: Option<Shelf> = None;
    let mut other_shelves: Vec<Shelf> = Vec::new();

    for shelf in all_res.shelves.drain(..) {
        if shelf.items.is_empty() || is_non_music_shelf_title(&shelf.title) {
            continue;
        }
        let lower = shelf.title.trim().to_lowercase();
        if top_shelf.is_none() && is_top_result_shelf_title(&lower) {
            top_shelf = Some(shelf);
        } else if songs_shelf.is_none() && (lower.contains("cancion") || lower.contains("canción") || lower.contains("song")) {
            songs_shelf = Some(shelf);
        } else if artists_shelf.is_none() && (lower.contains("artista") || lower.contains("artist")) {
            artists_shelf = Some(shelf);
        } else if albums_shelf.is_none() && (lower.contains("álbum") || lower.contains("album")) {
            albums_shelf = Some(shelf);
        } else if videos_shelf.is_none() && (lower.contains("vídeo") || lower.contains("video")) {
            videos_shelf = Some(shelf);
        } else if playlists_shelf.is_none() && (lower.contains("playlist") || lower.contains("lista")) {
            playlists_shelf = Some(shelf);
        } else {
            other_shelves.push(shelf);
        }
    }

    let mut seen_top_keys = std::collections::HashSet::new();
    if let Some(ref ts) = top_shelf {
        if let Some(first) = ts.items.first() {
            seen_top_keys.insert(card_dedup_key(first));
        }
    }

    // Enrich Songs shelf with parallel official Songs search so "Todo" shows rich studio tracks
    let mut songs_continuation: Option<String> = None;
    let mut extra_overflow_songs: Vec<BrowseCard> = Vec::new();
    if let Some(sr) = songs_res {
        songs_continuation = sr.continuation;
        let mut merged_songs: Vec<BrowseCard> = Vec::new();
        let mut seen_songs = seen_top_keys.clone();

        if let Some(existing) = songs_shelf.take() {
            for item in existing.items {
                if seen_songs.insert(card_dedup_key(&item)) {
                    merged_songs.push(item);
                }
            }
        }
        for s in sr.shelves {
            for item in s.items {
                if seen_songs.insert(card_dedup_key(&item)) {
                    merged_songs.push(item);
                }
            }
        }
        rank_cards_for_query(&mut merged_songs, query);

        // If InnerTube omitted a Top Result card, promote the #1 high-confidence exact match
        if top_shelf.is_none() {
            if let Some(best) = merged_songs.first() {
                let best_score = score_card_relevance(best, &norm_q, &q_tokens, 0);
                if best_score >= 165 {
                    let promoted = merged_songs.remove(0);
                    seen_top_keys.insert(card_dedup_key(&promoted));
                    top_shelf = Some(Shelf {
                        title: "Resultado principal".to_string(),
                        items: vec![promoted],
                        is_list: true,
                    });
                }
            }
        }

        if merged_songs.len() > 8 {
            extra_overflow_songs = merged_songs.split_off(8);
        }
        if !merged_songs.is_empty() {
            songs_shelf = Some(Shelf {
                title: "Canciones".to_string(),
                items: merged_songs,
                is_list: true,
            });
        }
    }

    let exact_artist_query = artists_shelf
        .as_ref()
        .and_then(|s| s.items.first())
        .map(|a| normalize_for_match(&a.title) == norm_q)
        .unwrap_or(false);

    let mut ordered: Vec<Shelf> = Vec::with_capacity(8);
    if let Some(ts) = top_shelf {
        ordered.push(ts);
    }
    if exact_artist_query {
        if let Some(ar) = artists_shelf.take() {
            ordered.push(ar);
        }
    }
    if let Some(ss) = songs_shelf {
        ordered.push(ss);
    }
    if let Some(ar) = artists_shelf {
        ordered.push(ar);
    }
    if let Some(al) = albums_shelf {
        ordered.push(al);
    }
    if let Some(vi) = videos_shelf {
        ordered.push(vi);
    }
    if let Some(pl) = playlists_shelf {
        ordered.push(pl);
    }
    ordered.extend(other_shelves);
    if !extra_overflow_songs.is_empty() {
        ordered.push(Shelf {
            title: "Más canciones".to_string(),
            items: extra_overflow_songs,
            is_list: true,
        });
    }

    SearchResult {
        query: query.to_string(),
        shelves: ordered,
        continuation: songs_continuation.or(all_res.continuation),
    }
}

pub fn parse_suggestions(json: &Value) -> Vec<String> {
    let mut out: Vec<String> = Vec::new();
    let mut seen: std::collections::HashSet<String> = std::collections::HashSet::new();
    let Some(sections) = json.get("contents").and_then(|v| v.as_array()) else {
        return out;
    };
    let mut push_unique = |raw: &str| {
        let trimmed = raw.trim();
        if trimmed.is_empty() {
            return;
        }
        let key = trimmed.to_lowercase();
        if seen.insert(key) {
            out.push(trimmed.to_string());
        }
    };
    for sec in sections {
        let Some(items) = sec
            .pointer("/searchSuggestionsSectionRenderer/contents")
            .and_then(|v| v.as_array())
        else {
            continue;
        };
        for item in items {
            if let Some(sr) = item.get("searchSuggestionRenderer") {
                if let Some(q) = sr
                    .pointer("/navigationEndpoint/searchEndpoint/query")
                    .and_then(|v| v.as_str())
                {
                    push_unique(q);
                } else if let Some(s) = sr.get("suggestion") {
                    push_unique(&join_runs(s));
                }
            } else if let Some(hr) = item.get("historySuggestionRenderer") {
                if let Some(q) = hr
                    .pointer("/navigationEndpoint/searchEndpoint/query")
                    .and_then(|v| v.as_str())
                {
                    push_unique(q);
                } else if let Some(s) = hr.get("suggestion") {
                    push_unique(&join_runs(s));
                }
            } else if let Some(col0) = item.pointer(
                "/musicResponsiveListItemRenderer/flexColumns/0/musicResponsiveListItemFlexColumnRenderer/text",
            ) {
                push_unique(&join_runs(col0));
            }
        }
    }
    out
}

pub fn parse_album(json: &Value, browse_id: &str) -> Option<AlbumDetail> {
    let two_col = json.pointer("/contents/twoColumnBrowseResultsRenderer");
    let (header, track_contents) = if let Some(tc) = two_col {
        let hdr = tc
            .pointer("/tabs/0/tabRenderer/content/sectionListRenderer/contents/0/musicResponsiveHeaderRenderer")
            .or_else(|| tc.pointer("/tabs/0/tabRenderer/content/sectionListRenderer/contents/0/musicDetailHeaderRenderer"));
        let tracks = tc
            .pointer("/secondaryContents/sectionListRenderer/contents/0/musicShelfRenderer/contents")
            .and_then(|v| v.as_array())
            .map(|v| v.as_slice())
            .unwrap_or(&[]);
        (hdr, tracks)
    } else {
        let hdr = json.pointer("/header/musicDetailHeaderRenderer");
        let tracks = json
            .pointer("/contents/singleColumnBrowseResultsRenderer/tabs/0/tabRenderer/content/sectionListRenderer/contents/0/musicShelfRenderer/contents")
            .and_then(|v| v.as_array())
            .map(|v| v.as_slice())
            .unwrap_or(&[]);
        (hdr, tracks)
    };

    let hdr = header?;
    let title = hdr.get("title").map(join_runs).unwrap_or_default();
    if title.is_empty() {
        return None;
    }
    let subtitle = hdr.get("subtitle").map(join_runs).unwrap_or_default();
    let thumbnail_url = best_thumbnail(hdr);

    let year = subtitle
        .split('•')
        .map(|s| s.trim())
        .find(|s| looks_like_year(s))
        .map(|s| s.to_string());

    let strapline = hdr
        .get("straplineTextOne")
        .or_else(|| hdr.get("subtitle"));
    let artist_name = strapline
        .map(join_runs)
        .unwrap_or_default()
        .split('•')
        .next()
        .unwrap_or("")
        .trim()
        .to_string();
    let artist_browse_id = hdr
        .pointer("/straplineTextOne/runs/0/navigationEndpoint/browseEndpoint/browseId")
        .and_then(|v| v.as_str())
        .map(|s| s.to_string());

    let playlist_id = json
        .pointer("/microformat/microformatDataRenderer/urlCanonical")
        .and_then(|v| v.as_str())
        .and_then(|u| u.split("list=").nth(1))
        .map(|s| s.to_string())
        .or_else(|| {
            hdr.pointer("/buttons")
                .and_then(|v| v.as_array())
                .and_then(|arr| {
                    arr.iter().find_map(|b| {
                        b.pointer("/musicPlayButtonRenderer/playNavigationEndpoint/watchPlaylistEndpoint/playlistId")
                            .and_then(|v| v.as_str())
                            .map(|s| s.to_string())
                    })
                })
        });

    let tracks = track_contents
        .iter()
        .filter_map(|c| {
            let item = c.get("musicResponsiveListItemRenderer")?;
            parse_responsive_track(
                item,
                Some((artist_name.as_str(), artist_browse_id.as_deref())),
                Some((title.as_str(), Some(browse_id))),
                thumbnail_url.as_deref(),
            )
        })
        .collect();

    Some(AlbumDetail {
        browse_id: browse_id.to_string(),
        playlist_id,
        title,
        artist_name,
        artist_browse_id,
        year,
        subtitle,
        thumbnail_url,
        tracks,
    })
}

pub fn parse_artist(json: &Value, browse_id: &str) -> Option<ArtistDetail> {
    let hdr = json
        .pointer("/header/musicImmersiveHeaderRenderer")
        .or_else(|| json.pointer("/header/musicVisualHeaderRenderer"))?;
    let name = hdr.get("title").map(join_runs).unwrap_or_default();
    if name.is_empty() {
        return None;
    }
    let description = hdr.get("description").map(join_runs).filter(|s| !s.is_empty());
    let subscribers = hdr
        .pointer("/subscriptionButton/subscribeButtonRenderer/subscriberCountText")
        .map(join_runs)
        .filter(|s| !s.is_empty());
    let thumbnail_url = hdr
        .pointer("/thumbnail/musicThumbnailRenderer/thumbnail/thumbnails")
        .or_else(|| hdr.pointer("/foregroundThumbnail/musicThumbnailRenderer/thumbnail/thumbnails"))
        .and_then(|v| v.as_array())
        .and_then(|arr| {
            arr.iter()
                .filter_map(|t| {
                    let u = t.get("url")?.as_str()?;
                    let w = t.get("width").and_then(|v| v.as_u64()).unwrap_or(0);
                    Some((w, u))
                })
                .max_by_key(|(w, _)| *w)
                .map(|(_, u)| normalize_thumb_url(u))
        });

    let sections = json
        .pointer("/contents/singleColumnBrowseResultsRenderer/tabs/0/tabRenderer/content/sectionListRenderer/contents")
        .and_then(|v| v.as_array())
        .map(|v| v.as_slice())
        .unwrap_or(&[]);

    let mut top_songs = Vec::new();
    let mut other_sections = Vec::new();

    for sec in sections {
        if let Some(ms) = sec.get("musicShelfRenderer") {
            if top_songs.is_empty() {
                let items = ms
                    .get("contents")
                    .and_then(|v| v.as_array())
                    .map(|v| v.as_slice())
                    .unwrap_or(&[]);
                for c in items {
                    if let Some(it) = c.get("musicResponsiveListItemRenderer") {
                        if let Some(track) = parse_responsive_track(
                            it,
                            Some((name.as_str(), Some(browse_id))),
                            None,
                            None,
                        ) {
                            top_songs.push(track);
                        }
                    }
                }
                continue;
            }
        }
        other_sections.push(sec.clone());
    }

    let shelves = parse_section_list(&other_sections);

    Some(ArtistDetail {
        browse_id: browse_id.to_string(),
        name,
        description,
        subscribers,
        thumbnail_url,
        top_songs,
        shelves,
    })
}

pub fn parse_playlist(json: &Value, browse_id: &str) -> Option<PlaylistDetail> {
    let two_col = json.pointer("/contents/twoColumnBrowseResultsRenderer");
    let (header, track_contents, playlist_id) = if let Some(tc) = two_col {
        let sec0 = tc.pointer("/tabs/0/tabRenderer/content/sectionListRenderer/contents/0");
        let hdr = sec0
            .and_then(|s| s.get("musicResponsiveHeaderRenderer"))
            .or_else(|| {
                sec0.and_then(|s| {
                    s.pointer("/musicEditablePlaylistDetailHeaderRenderer/header/musicResponsiveHeaderRenderer")
                })
            })
            .or_else(|| sec0.and_then(|s| s.get("musicDetailHeaderRenderer")));

        let pls = tc.pointer("/secondaryContents/sectionListRenderer/contents/0/musicPlaylistShelfRenderer")
            .or_else(|| tc.pointer("/secondaryContents/sectionListRenderer/contents/0/musicShelfRenderer"));

        let pid = pls
            .and_then(|p| p.get("playlistId"))
            .and_then(|v| v.as_str())
            .map(|s| s.to_string())
            .or_else(|| browse_id.strip_prefix("VL").map(|s| s.to_string()));

        let tracks = pls
            .and_then(|p| p.get("contents"))
            .and_then(|v| v.as_array())
            .map(|v| v.as_slice())
            .unwrap_or(&[]);

        (hdr, tracks, pid)
    } else {
        let hdr = json
            .pointer("/header/musicDetailHeaderRenderer")
            .or_else(|| json.pointer("/header/musicResponsiveHeaderRenderer"))
            .or_else(|| {
                json.pointer("/header/musicEditablePlaylistDetailHeaderRenderer/header/musicDetailHeaderRenderer")
            })
            .or_else(|| {
                json.pointer("/header/musicEditablePlaylistDetailHeaderRenderer/header/musicResponsiveHeaderRenderer")
            });
        let pls = json
            .pointer("/contents/singleColumnBrowseResultsRenderer/tabs/0/tabRenderer/content/sectionListRenderer/contents/0/musicPlaylistShelfRenderer")
            .or_else(|| {
                json.pointer("/contents/singleColumnBrowseResultsRenderer/tabs/0/tabRenderer/content/sectionListRenderer/contents/0/musicShelfRenderer")
            });
        let pid = pls
            .and_then(|p| p.get("playlistId"))
            .and_then(|v| v.as_str())
            .map(|s| s.to_string())
            .or_else(|| browse_id.strip_prefix("VL").map(|s| s.to_string()));
        let tracks = pls
            .and_then(|p| p.get("contents"))
            .and_then(|v| v.as_array())
            .map(|v| v.as_slice())
            .unwrap_or(&[]);
        (hdr, tracks, pid)
    };

    let hdr = header?;
    let title = hdr.get("title").map(join_runs).unwrap_or_default();
    if title.is_empty() {
        return None;
    }
    let subtitle = hdr
        .get("secondSubtitle")
        .or_else(|| hdr.get("subtitle"))
        .map(join_runs)
        .unwrap_or_default();
    let author = hdr
        .get("straplineTextOne")
        .or_else(|| hdr.get("subtitle"))
        .map(join_runs)
        .filter(|s| !s.is_empty());
    let thumbnail_url = best_thumbnail(hdr);

    let tracks = track_contents
        .iter()
        .filter_map(|c| {
            let item = c.get("musicResponsiveListItemRenderer")?;
            parse_responsive_track(item, None, None, thumbnail_url.as_deref())
        })
        .collect();

    Some(PlaylistDetail {
        browse_id: browse_id.to_string(),
        playlist_id,
        title,
        author,
        subtitle,
        thumbnail_url,
        tracks,
        is_local: false,
    })
}

pub fn parse_next_radio(json: &Value) -> Vec<Track> {
    let contents = json
        .pointer("/contents/singleColumnMusicWatchNextResultsRenderer/tabbedRenderer/watchNextTabbedResultsRenderer/tabs/0/tabRenderer/content/musicQueueRenderer/content/playlistPanelRenderer/contents")
        .and_then(|v| v.as_array());

    let Some(items) = contents else {
        return vec![];
    };

    let mut tracks = Vec::new();
    for item in items {
        let Some(p) = item.get("playlistPanelVideoRenderer").or_else(|| {
            item.pointer("/playlistPanelVideoWrapperRenderer/primaryRenderer/playlistPanelVideoRenderer")
        }) else {
            continue;
        };
        let Some(video_id) = p.get("videoId").and_then(|v| v.as_str()) else {
            continue;
        };
        let title = p.get("title").map(join_runs).unwrap_or_default();
        if title.is_empty() {
            continue;
        }
        let byline_runs = p
            .pointer("/longBylineText/runs")
            .or_else(|| p.pointer("/shortBylineText/runs"))
            .and_then(|v| v.as_array())
            .map(|v| v.as_slice())
            .unwrap_or(&[]);
        let (artists, album_title, album_browse_id, _) = extract_artists_and_meta(byline_runs);
        let artist_display = if artists.is_empty() {
            p.get("shortBylineText").map(join_runs).unwrap_or_default()
        } else {
            artists
                .iter()
                .map(|a| a.name.as_str())
                .collect::<Vec<_>>()
                .join(", ")
        };
        let duration_text = p
            .get("lengthText")
            .map(join_runs)
            .filter(|s| looks_like_duration(s));
        let duration_ms = duration_text.as_deref().and_then(parse_duration_ms);
        let thumbnail_url = best_thumbnail(p);

        let vtype = p
            .pointer("/navigationEndpoint/watchEndpoint/watchEndpointMusicSupportedConfigs/watchEndpointMusicConfig/musicVideoType")
            .and_then(|v| v.as_str())
            .unwrap_or("");
        let is_video = vtype.contains("OMV") || vtype.contains("UGC");

        tracks.push(Track {
            video_id: video_id.to_string(),
            title,
            artists,
            artist_display,
            album_title,
            album_browse_id,
            duration_text,
            duration_ms,
            thumbnail_url,
            is_explicit: has_explicit_badge(p),
            is_video,
        });
    }
    tracks
}

pub fn parse_account_info(json: &Value) -> AccountInfo {
    let hdr = json
        .pointer("/actions/0/openPopupAction/popup/multiPageMenuRenderer/header/activeAccountHeaderRenderer");
    let Some(h) = hdr else {
        return AccountInfo {
            signed_in: true,
            name: None,
            handle: None,
            avatar_url: None,
        };
    };
    let name = h.get("accountName").map(join_runs).filter(|s| !s.is_empty());
    let handle = h
        .get("channelHandle")
        .or_else(|| h.get("email"))
        .map(join_runs)
        .filter(|s| !s.is_empty());
    let avatar_url = h
        .pointer("/accountPhoto/thumbnails")
        .and_then(|v| v.as_array())
        .and_then(|arr| {
            arr.iter()
                .filter_map(|t| {
                    let u = t.get("url")?.as_str()?;
                    let w = t.get("width").and_then(|v| v.as_u64()).unwrap_or(0);
                    Some((w, u))
                })
                .max_by_key(|(w, _)| *w)
                .map(|(_, u)| normalize_thumb_url(u))
        });

    AccountInfo {
        signed_in: true,
        name,
        handle,
        avatar_url,
    }
}

pub fn parse_remote_playlists(json: &Value) -> Vec<BrowseCard> {
    let mut out = Vec::new();
    let sections = json
        .pointer("/contents/singleColumnBrowseResultsRenderer/tabs/0/tabRenderer/content/sectionListRenderer/contents")
        .and_then(|v| v.as_array())
        .map(|v| v.as_slice())
        .unwrap_or(&[]);

    for sec in sections {
        let items = sec
            .pointer("/gridRenderer/items")
            .or_else(|| sec.pointer("/musicCarouselShelfRenderer/contents"))
            .or_else(|| sec.pointer("/musicShelfRenderer/contents"))
            .and_then(|v| v.as_array())
            .map(|v| v.as_slice())
            .unwrap_or(&[]);
        for it in items {
            let card = if let Some(two) = it.get("musicTwoRowItemRenderer") {
                parse_two_row_item(two)
            } else if let Some(resp) = it.get("musicResponsiveListItemRenderer") {
                parse_responsive_list_card(resp)
            } else {
                None
            };
            if let Some(c) = card {
                if let Some(bid) = c.browse_id.as_deref() {
                    if bid.starts_with("VL") || bid.starts_with("PL") || bid.starts_with("LM") {
                        out.push(c);
                    }
                }
            }
        }
    }
    out
}

pub fn parse_remote_history(json: &Value) -> Vec<Track> {
    let mut out = Vec::new();
    let sections = json
        .pointer("/contents/singleColumnBrowseResultsRenderer/tabs/0/tabRenderer/content/sectionListRenderer/contents")
        .or_else(|| json.pointer("/contents/twoColumnBrowseResultsRenderer/secondaryContents/sectionListRenderer/contents"))
        .or_else(|| json.pointer("/contents/twoColumnBrowseResultsRenderer/tabs/0/tabRenderer/content/sectionListRenderer/contents"))
        .and_then(|v| v.as_array())
        .map(|v| v.as_slice())
        .unwrap_or(&[]);

    for sec in sections {
        if let Some(items) = sec
            .pointer("/musicShelfRenderer/contents")
            .and_then(|v| v.as_array())
        {
            for it in items {
                if let Some(resp) = it.get("musicResponsiveListItemRenderer") {
                    if let Some(track) = parse_responsive_track(resp, None, None, None) {
                        out.push(track);
                    }
                }
            }
        }
        if let Some(item_sections) = sec
            .pointer("/itemSectionRenderer/contents")
            .and_then(|v| v.as_array())
        {
            for inner in item_sections {
                if let Some(items) = inner
                    .pointer("/musicShelfRenderer/contents")
                    .and_then(|v| v.as_array())
                {
                    for it in items {
                        if let Some(resp) = it.get("musicResponsiveListItemRenderer") {
                            if let Some(track) = parse_responsive_track(resp, None, None, None) {
                                out.push(track);
                            }
                        }
                    }
                }
            }
        }
    }
    out
}

pub fn looks_like_video_title(title: &str) -> bool {
    let lower = title.to_lowercase();
    const MARKERS: &[&str] = &[
        "official video",
        "official music video",
        "music video",
        "video oficial",
        "vídeo oficial",
        "videoclip",
        "official visualizer",
        "visualizer",
        "video musical",
        "vídeo musical",
        "(video)",
        "[video]",
    ];
    MARKERS.iter().any(|m| lower.contains(m))
}

fn extract_card_artist_name(card: &BrowseCard) -> String {
    let skip = [
        "canción", "cancion", "song", "vídeo", "video", "videoclip", "music video",
        "sencillo", "single", "ep", "álbum", "album", "artista", "artist", "perfil", "profile",
    ];
    for seg in card.subtitle.split('•').map(str::trim) {
        let lower = seg.to_lowercase();
        if seg.is_empty()
            || skip.contains(&lower.as_str())
            || looks_like_duration(seg)
            || looks_like_year(seg)
            || lower.contains("reproduccion")
            || lower.contains("views")
            || lower.contains("plays")
        {
            continue;
        }
        return seg.to_string();
    }
    String::new()
}

pub fn pick_best_studio_candidate(
    source: &Track,
    candidates: &[BrowseCard],
    expected_album_id: Option<&str>,
    expected_album_title: Option<&str>,
) -> Option<Track> {
    let src_clean = crate::innertube::lyrics::clean_title(&source.title);
    let src_norm = normalize_for_match(&src_clean);
    if src_norm.is_empty() {
        return None;
    }
    let src_title_full_norm = normalize_for_match(&source.title);
    let src_tokens: Vec<&str> = src_norm.split_whitespace().collect();

    let src_primary_artist = source
        .artists
        .first()
        .map(|a| a.name.as_str())
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(&source.artist_display);
    let src_primary_artist_clean = crate::innertube::lyrics::primary_artist_name(src_primary_artist);
    let src_artist_norm = normalize_for_match(&src_primary_artist_clean);
    let src_artist_id = source.artists.first().and_then(|a| a.browse_id.as_deref());
    let src_artist_tokens: Vec<&str> = src_artist_norm.split_whitespace().collect();

    let norm_expected_album = expected_album_title
        .map(normalize_for_match)
        .filter(|s| !s.is_empty());

    const VARIANT_MARKERS: &[&str] = &[
        "live",
        "en vivo",
        "remix",
        "acoustic",
        "acustico",
        "cover",
        "karaoke",
        "instrumental",
        "sped up",
        "slowed",
        "nightcore",
        "tribute",
        "tributo",
        "8d",
        "unplugged",
        "demo",
        "orchestral",
        "piano version",
        "lofi",
        "lo fi",
    ];

    let mut best: Option<(i32, Track)> = None;

    for card in candidates {
        if card.kind != ItemKind::Song {
            continue;
        }
        let Some(ref cand_vid) = card.video_id else {
            continue;
        };
        if cand_vid.trim().is_empty() || cand_vid == &source.video_id {
            continue;
        }

        let cand_clean = crate::innertube::lyrics::clean_title(&card.title);
        let cand_norm = normalize_for_match(&cand_clean);
        if cand_norm.is_empty() {
            continue;
        }
        let cand_title_full_norm = normalize_for_match(&card.title);

        // Strictly reject variant mismatches unless the source itself requested that variant
        let mut variant_mismatch = false;
        for &marker in VARIANT_MARKERS {
            let cand_has = cand_title_full_norm.split_whitespace().any(|w| w == marker)
                || (marker.contains(' ') && cand_title_full_norm.contains(marker));
            if cand_has {
                let src_has = src_title_full_norm.split_whitespace().any(|w| w == marker)
                    || (marker.contains(' ') && src_title_full_norm.contains(marker));
                if !src_has {
                    variant_mismatch = true;
                    break;
                }
            }
        }
        if variant_mismatch {
            continue;
        }

        // Strict title matching
        let title_score = if cand_norm == src_norm {
            120
        } else {
            let cand_tokens: Vec<&str> = cand_norm.split_whitespace().collect();
            let all_src_in_cand = !src_tokens.is_empty()
                && src_tokens.iter().all(|t| cand_tokens.contains(t));
            let all_cand_in_src = !cand_tokens.is_empty()
                && cand_tokens.iter().all(|t| src_tokens.contains(t));
            let len_ratio = cand_norm.len().min(src_norm.len()) as f32
                / cand_norm.len().max(src_norm.len()).max(1) as f32;
            if (all_src_in_cand || all_cand_in_src) && len_ratio >= 0.72 {
                85
            } else {
                continue;
            }
        };

        // Strict artist matching
        let cand_artist = extract_card_artist_name(card);
        let cand_artist_norm = normalize_for_match(&crate::innertube::lyrics::primary_artist_name(&cand_artist));
        let cand_sub_norm = normalize_for_match(&card.subtitle);
        let id_match = match (src_artist_id, card.artist_browse_id.as_deref()) {
            (Some(sa), Some(ca)) if !sa.is_empty() && !ca.is_empty() => sa == ca,
            _ => false,
        };
        let artist_match = id_match
            || src_artist_norm.is_empty()
            || cand_artist_norm == src_artist_norm
            || cand_sub_norm.contains(&src_artist_norm)
            || (!src_artist_tokens.is_empty()
                && src_artist_tokens
                    .iter()
                    .all(|t| cand_sub_norm.split_whitespace().any(|w| w == *t)));
        if !artist_match {
            continue;
        }

        // Duration guard: music videos may be up to 120s longer (intros/outros/skits),
        // studio track should not exceed video duration by > 25s
        let cand_dur_text = card.duration_text.clone().or_else(|| {
            card.subtitle
                .split('•')
                .map(str::trim)
                .find(|s| looks_like_duration(s))
                .map(str::to_string)
        });
        let cand_dur_ms = cand_dur_text.as_deref().and_then(parse_duration_ms);
        let mut dur_score = 0;
        if let (Some(src_ms), Some(c_ms)) = (source.duration_ms, cand_dur_ms) {
            if src_ms >= 120_000 && c_ms < 45_000 {
                continue;
            }
            if c_ms > src_ms.saturating_add(25_000) {
                continue;
            }
            if src_ms > c_ms.saturating_add(120_000) {
                continue;
            }
            let diff = src_ms.abs_diff(c_ms);
            dur_score = if diff <= 8_000 {
                40
            } else if diff <= 25_000 {
                20
            } else {
                0
            };
        }

        let mut score = title_score + dur_score;
        if id_match {
            score += 45;
        }
        if let Some(ref exp_alb) = norm_expected_album {
            if cand_sub_norm.contains(exp_alb) {
                score += 60;
            }
        }
        if cand_norm == src_norm && source.album_browse_id.is_some() && expected_album_id.is_some() {
            score += 10;
        }

        let resolved_artist_display = if !cand_artist.is_empty() {
            cand_artist.clone()
        } else {
            source.artist_display.clone()
        };
        let resolved_artists = if !cand_artist.is_empty() {
            vec![ArtistRef {
                name: cand_artist,
                browse_id: card.artist_browse_id.clone().or_else(|| src_artist_id.map(str::to_string)),
            }]
        } else {
            source.artists.clone()
        };

        let track = Track {
            video_id: cand_vid.clone(),
            title: card.title.clone(),
            artists: resolved_artists,
            artist_display: resolved_artist_display,
            album_title: source.album_title.clone(),
            album_browse_id: source.album_browse_id.clone().or_else(|| expected_album_id.map(str::to_string)),
            duration_text: cand_dur_text.or_else(|| source.duration_text.clone()),
            duration_ms: cand_dur_ms.or(source.duration_ms),
            thumbnail_url: card.thumbnail_url.clone().or_else(|| source.thumbnail_url.clone()),
            is_explicit: source.is_explicit,
            is_video: false,
        };

        if best.as_ref().map(|(bs, _)| score > *bs).unwrap_or(true) {
            best = Some((score, track));
        }
    }

    best.map(|(_, tr)| tr)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_looks_like_video_title_and_pick_studio() {
        assert!(looks_like_video_title("Blinding Lights (Official Video)"));
        assert!(looks_like_video_title("Song Name [Video Oficial]"));
        assert!(looks_like_video_title("Track (Official Music Video)"));
        assert!(!looks_like_video_title("Blinding Lights"));
        assert!(!looks_like_video_title("Normal Song (Part 2)"));

        let source = Track {
            video_id: "omv_123".to_string(),
            title: "Blinding Lights (Official Video)".to_string(),
            artists: vec![ArtistRef {
                name: "The Weeknd".to_string(),
                browse_id: Some("UC_weeknd".to_string()),
            }],
            artist_display: "The Weeknd".to_string(),
            album_title: None,
            album_browse_id: None,
            duration_text: Some("4:22".to_string()),
            duration_ms: Some(262_000),
            thumbnail_url: None,
            is_explicit: false,
            is_video: true,
        };

        let mk_card = |kind: ItemKind, vid: &str, title: &str, sub: &str, dur: &str, aid: Option<&str>| BrowseCard {
            kind,
            title: title.to_string(),
            subtitle: sub.to_string(),
            video_id: Some(vid.to_string()),
            browse_id: None,
            playlist_id: None,
            thumbnail_url: None,
            duration_text: Some(dur.to_string()),
            artist_browse_id: aid.map(str::to_string),
        };

        let candidates = vec![
            mk_card(ItemKind::Video, "omv_123", "Blinding Lights (Official Video)", "Vídeo • The Weeknd • 4:22", "4:22", Some("UC_weeknd")),
            mk_card(ItemKind::Song, "live_1", "Blinding Lights (Live)", "Canción • The Weeknd • 3:40", "3:40", Some("UC_weeknd")),
            mk_card(ItemKind::Song, "remix_1", "Blinding Lights (Remix)", "Canción • The Weeknd • 3:25", "3:25", Some("UC_weeknd")),
            mk_card(ItemKind::Song, "wrong_artist", "Blinding Lights", "Canción • Karaoke Stars • 3:20", "3:20", Some("UC_other")),
            mk_card(ItemKind::Song, "studio_ok", "Blinding Lights", "Canción • The Weeknd • After Hours • 3:20", "3:20", Some("UC_weeknd")),
        ];

        let picked = pick_best_studio_candidate(&source, &candidates, None, Some("After Hours")).unwrap();
        assert_eq!(picked.video_id, "studio_ok");
        assert!(!picked.is_video);

        // Should reject if only variant tracks are present
        let only_variants = vec![
            mk_card(ItemKind::Song, "live_1", "Blinding Lights (Live)", "Canción • The Weeknd • 3:40", "3:40", Some("UC_weeknd")),
            mk_card(ItemKind::Song, "cov_1", "Blinding Lights (Cover)", "Canción • The Weeknd • 3:20", "3:20", Some("UC_weeknd")),
        ];
        assert!(pick_best_studio_candidate(&source, &only_variants, None, None).is_none());
    }

    #[test]
    fn test_parse_duration_ms() {
        assert_eq!(parse_duration_ms("5:38"), Some(338_000));
        assert_eq!(parse_duration_ms("0:09"), Some(9_000));
        assert_eq!(parse_duration_ms("1:02:03"), Some(3_723_000));
        assert_eq!(parse_duration_ms("invalid"), None);
        assert_eq!(parse_duration_ms(""), None);
    }

    #[test]
    fn test_normalize_thumb_url() {
        assert_eq!(
            normalize_thumb_url("//lh3.googleusercontent.com/abc=w60-h60-l90-rj"),
            "https://lh3.googleusercontent.com/abc=w544-h544-l90-rj"
        );
        assert_eq!(
            normalize_thumb_url("https://yt3.googleusercontent.com/xyz=w120-h120-l90-rj"),
            "https://yt3.googleusercontent.com/xyz=w544-h544-l90-rj"
        );
        assert_eq!(
            normalize_thumb_url("https://lh3.googleusercontent.com/a/ACg8ocXYZ=s88-c-k-c0x00ffffff-no-rj"),
            "https://lh3.googleusercontent.com/a/ACg8ocXYZ=s256-c"
        );
        assert_eq!(
            normalize_thumb_url("https://yt3.ggpht.com/abc=s64-c-mo"),
            "https://yt3.ggpht.com/abc=s256-c"
        );
        assert_eq!(
            normalize_thumb_url("https://i.ytimg.com/vi/abc/hqdefault.jpg"),
            "https://i.ytimg.com/vi/abc/hqdefault.jpg"
        );
    }

    #[test]
    fn test_search_ranking_and_accent_folding() {
        let mk = |kind: ItemKind, title: &str, subtitle: &str, vid: &str| BrowseCard {
            kind,
            title: title.to_string(),
            subtitle: subtitle.to_string(),
            video_id: Some(vid.to_string()),
            browse_id: None,
            playlist_id: None,
            thumbnail_url: None,
            duration_text: Some("4:00".to_string()),
            artist_browse_id: None,
        };
        let mut items = vec![
            mk(ItemKind::Video, "Tití Me Preguntó (Karaoke Version)", "Vídeo • Karaoke Hits", "v_kar"),
            mk(ItemKind::Song, "Tití Me Preguntó (8D Audio Sped Up)", "Canción • Remix Lab", "v_8d"),
            mk(ItemKind::Song, "Tití Me Preguntó", "Canción • Bad Bunny • Un Verano Sin Ti", "v_real"),
        ];
        rank_cards_for_query(&mut items, "titi me pregunto bad bunny");
        assert_eq!(items[0].video_id.as_deref(), Some("v_real"));
    }
}
