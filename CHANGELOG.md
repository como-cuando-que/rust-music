# Changelog

**🇺🇸 English** · [🇪🇸 Español](CHANGELOG.es.md)

All notable changes to **Rust Music** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.6.0] - 2027-01-02

### Added
- **Gapless playback:** Prioritizes **WebM/Opus (`itag 251`)** via `ANDROID_VR` with native Matroska `CodecDelay`/`DiscardPadding` metadata, aggressive next-track preloading (`600 ms`, `2 MB` for the immediate next track, plus `StreamInfo` pre-resolution even when preload count is `0`), and an ultra-conservative start-of-stream digital padding trimmer (`GaplessSilenceTrimAudioProcessor`, `< -72 dBFS`, max `55 ms`) for fallback AAC streams. Toggleable under *Settings → Playback & Queue*.
- **Studio / album audio priority over official videos:** Detects `OMV`/`UGC` vs `ATV` from InnerTube (`Track.is_video`), resolves clean studio versions via `SearchFilter::Songs` with strict zero-false-positive matching (rejecting unrequested `Live`, `Remix`, `Cover`, `Acoustic`, `Karaoke`, etc.) and persistent SQLite caching (`studio_track_map`, 30-day TTL hits / 24 h misses), and ensures studio cuts inside `get_album` via the official audio playlist (`OLAK5uy_...`). Toggleable under *Settings → Playback & Queue*.
- **Audio output device switcher in player:** Switch between **phone speaker**, **Bluetooth headphones/speakers**, **wired/USB audio**, or the **system media output panel** directly from the full-screen player (`AudioOutputManager` + Media3 custom `SessionCommand`).
- **Adaptive performance mode (`Auto`, `Low-end`, `Full`):** Detects low-RAM hardware (`isLowRamDevice` / `≤ 3.5 GB` RAM / `≤ 4` cores) and Android's `ANIMATOR_DURATION_SCALE` / `TRANSITION_ANIMATION_SCALE` to skip animations, pause animated album covers and search placeholder rotation, lower blur resolution, and switch lyrics to `30 Hz` without character shadows — leaving mid/high-end devices completely untouched. Added under *Settings → Interface & Navigation*.
- **Short post-update "What's New" dialog:** Shows a concise, dismissible summary once on launch after upgrading (skipped automatically on fresh installs), while keeping the full detailed changelog under *Settings → About → What's new in this version*.

### Changed
- **Default visual style on fresh install:** New installations now default to **Original** (existing users keep their saved visual style preference).
- **Faster lyrics source lookup (`LRC.red`, `KuGou`, `NetEase 163`):** Parallel Deezer `ISRC` lookups with in-memory caching in `LRC.red`, `https://` + early duration filter in `KuGou`, faster `cloudsearch/pc` endpoint with fallback in `NetEase`, `3.2 s` per-step HTTP timeouts, and full background provider pre-probing in `TrackPreloader` so the source picker opens warm.
- **Scroll & memory optimizations:** Added explicit `key` and `contentType` across `DetailScreens` lists/carousels and reduced Coil memory cache footprint to `15%` on low-RAM hardware.

### Fixed
- **Duplicate album, artist & playlist opens:** Added `navigateDetailSafe` (`420 ms` debounce, `Lifecycle.State.RESUMED` check, `launchSingleTop = true`, and duplicate-route guard), `popBackStackSafe`, and `rememberDebouncedClick` on cards.

## [0.5.2] - 2027-01-02

### Fixed
- **Automatic updater `HTTP 304 Not Modified` bug:** Fixed `AppUpdater.checkForUpdates()` returning `UpToDate` on `HTTP 304` after process restart cleared RAM-only state, which hid already published updates. Discovered release metadata is now persisted locally (`cachedLatestReleaseJson` + `AppUpdater.hydrateFromCache()`) and only sends `If-None-Match` when cached metadata exists.
- **Cold-start update prompt & stale snooze cleanup:** `YtMusicRoot` now surfaces a persisted non-snoozed update on launch without waiting for the next network interval, clears obsolete snooze state once upgraded (or when a newer tag arrives), and resets cached downloaded APKs when the target tag changes.
- **GitHub rate-limit handling:** Added explicit friendly error messaging on `HTTP 403` / `429` responses.

### Added
- **Manual "Check for updates now" button:** Added under *Settings → About* (`Buscar actualizaciones ahora`) to bypass the cooldown interval and force a fresh check against GitHub Releases.
- **Configurable auto-check interval:** Wired `UpdateCheckInterval` in *Settings → About* with **Every 12 h**, **Daily**, **Weekly**, **Monthly**, and **Custom** (`12 h` to `30 days` via a portal-backed `AdaptiveInTreeDialog`).

## [0.5.1] - 2027-01-02

### Fixed
- **Liquid Glass circular `HazeState` crashes:** Added a root-level modal portal (`RootModalPortalState`) in `YtMusicRoot` plus a cycle-prevention guard (`LocalActiveHazeSource`) so all 9 `AdaptiveInTreeDialog` overlays launched inside `NavHost` (*Renew Downloads list* inside/outside the playlist and in *Settings*, *What's New*, *Fixed Lyrics Source*, *Custom Limit*, and *Create / Delete playlists*) project cleanly outside `liquidGlassSource(mainHazeState)` with live blur over the entire screen.
- **Immediate & persistent offline Home detection:** Fixed `NetworkMonitor.onLost` to mark offline immediately without querying Android's dying interface synchronously (followed by a 400 ms debounced handoff re-check), and persisted `AppScreenCache.isConfirmedOffline` so returning from the *Downloads* playlist keeps *Home* in offline mode until connectivity returns.

### Changed
- **Distinct, non-duplicate offline Home sections:** Hides the 4 unused online tabs while offline and replaces repeated lists with 4 distinct SQLite-backed sections (*Offline Quick Picks* reshuffled on pull-to-refresh, *Your Downloaded Favorites*, *On-Device Artist Mixes*, and *Albums & Recently Downloaded*). Exported `get_most_played_tracks` from `ytmusic_core`.
- **Grouped Home shelf layout settings:** Consolidated the unbounded dynamic shelf list in *Settings → Interface & Navigation* into **5 clean categories** (*Quick Picks & Suggestions*, *Listen Again & Favorites*, *Mixes, Radios & Playlists*, *Music Videos*, and *Albums, Trends & Releases*).

## [0.5.0] - 2027-01-02

### Added
- **Complete offline download bundle (audio + lyrics + cover + animated cover):** Downloading tracks (manual or automatic) now also saves synced/karaoke lyrics in SQLite (`offline_lyrics`) and the direct Apple Music AVC SDR `.mp4` motion artwork for true zero-network playback (`filesDir/downloads/animated/`).
- **Reactive offline Home mode:** `NetworkMonitor` tracks validated connectivity in real time. When offline, *Home* displays an *Offline* status banner and renders downloaded tracks in the same shelf layout (*4-Row List* / *Cards*, using local cover art) with a continuous offline queue; when connectivity returns, *Home* refreshes automatically and `TrackDownloadManager` resumes pending downloads.
- **Taste-driven auto-downloads & daily regeneration:** Auto-download now builds its playlist from your *Likes* and *most-played tracks* (`play_count DESC`), with an optional **«Blend with recommendations»** toggle (off by default) and a new **Daily** regeneration schedule (*Never / Daily / Weekly / Biweekly / Monthly*).
- **Animated cover in MiniPlayer:** Displays the motion artwork inside the minimized player (local `.mp4` or cached/remote `.m3u8`) while guaranteeing only a single video decoder is active at a time between `MiniPlayer` and `FullPlayerScreen`.
- **Automatic ETag-cached updater:** Removed manual update checks in favor of quiet automatic checks every 12 hours using conditional HTTP `If-None-Match` (`304 Not Modified`), prompting with **Download** or **Remind later** (24-hour snooze).

### Changed
- **Full in-tree visual cohesion (`Liquid Glass`, `Material You`, `Original`):** Replaced cross-window Material 3 `DropdownMenu`, `AlertDialog`, and `Dialog` surfaces with in-tree overlays sampling `mainHazeState` / `playerHazeState` live — covering every track 3-dot button (`⋮` across *Home*, *Search* including a new `⋮` button on *Top Result*, *Library*, *Playlists*, *Albums*, and *Artists*), the player `•••` and Shuffle/Repeat popovers, queue context/details dialogs, lyrics provider pickers, Settings dialogs/chips/sliders (`LiquidGlassSlider`), and adaptive `PullToRefresh` indicators.
- **Adaptive queue swipe-action pills:** Redesigned *Remove*, *Play Next*, and *Toggle Like* swipe reveals plus drag-reorder state and active track tinting inside the player queue to match *Liquid Glass* (frosted capsules with luminous borders), *Material You Expressive* (`CircleShape` tonal-to-accent stadium pills), and *Original* themes.
- **Updated launcher & brand icon:** Rebuilt `ic_launcher_background`, `ic_launcher_foreground`, `ic_launcher_monochrome` (Android 13+ themed icons), and `ic_app_logo_full` to match the repository's glossy gradient `assets/logo.svg` 1:1.
- **Pinned «Descargas» playlist:** Now rendered first at the very top of *Library → Playlists*, above remote YouTube Music playlists.

### Fixed
- **Top black strip in Playlist/Album/Artist details:** Replaced the separate `Column` back-button row with a full-bleed `Box`, continuous cover-tinted atmospheric gradient starting at `y = 0`, and a floating adaptive back button.
- **4-tab back-to-root navigation:** Tracks `activeTopLevelTab` across the `NavHost` back stack so tapping *Home*, *Search*, *Library*, or *Settings* while inside any nested detail screen cleanly pops back to that tab's root (and keeps the active tab highlighted in the navigation dock).
- **Google account avatar in *Settings → Account & Data*:** Renders the user's profile picture in both the main Settings card and the Account detail card, preserves `=s256-c` on Google avatar URLs in `normalize_thumb_url`, and refreshes account metadata automatically when online (`refresh_account_info`).

## [0.4.0] - 2027-01-01

### Added
- **Offline music downloads (enabled by default):** Manual downloads are ready out of the box across tracks, albums, and playlists, saving audio and cover art into dedicated storage (`filesDir/downloads/`) outside ExoPlayer's LRU cache so tracks are never evicted. Completed tracks play directly from disk via `OfflineAwareDataSource` with zero network usage and an `OFFLINE` quality badge.
- **Exclusive local playlist & smart auto-download:** Optional *Auto-download* toggle under *Settings → Downloads & Offline* backed by a protected local-only playlist (**«Descargas»**, never uploaded to Google). Supports a configurable limit from **50 tracks upward** (`50, 75, 100, 150, 200, 300, 500` presets or custom `≥ 50`). Any manual download automatically joins this playlist (`MANUAL` origin, protecting it or promoting an existing `AUTO` entry); expanding the limit downloads only the remaining deficit (`max(0, limit - total)`).
- **Playlist regeneration (keep or wipe manual downloads):** Renew the exclusive downloads playlist on demand or on a schedule (*Never / Weekly / Biweekly / Monthly*), choosing whether to **preserve your manual downloads** (`KEEP_MANUAL`) or **wipe the entire list** (`WIPE_ALL`) before generating a fresh mix.
- **Animated album covers (Apple Music HLS):** New Rust resolver (`innertube/artwork.rs`) fetches public Apple Music motion artwork `.m3u8` streams (`1:1` square and `3:4` tall) with SQLite TTL caching. Rendered silently on a Compose-friendly `TextureView` (`media3-exoplayer-hls`) with Apple Music-style bottom gradient feathering strictly while the player is visible, plus *Wi-Fi only* toggle.

### Changed
- **Rust core & playback preloader:** Expanded Tokio runtime from 2 to 4 worker threads, added non-destructive SQLite schema migrations to store full `artists_json` and `is_explicit` across *Likes*, *History*, and *Local Playlists*, and updated `TrackPreloader` to skip already-downloaded tracks and linear preloading when *Shuffle* is active.
- **Local playlist protection:** Added a confirmation dialog before deleting local playlists in *Library* and protected the exclusive Downloads playlist from accidental deletion.

### Fixed
- **Queue & session reliability:** Fixed Rust/ExoPlayer index desynchronization when adding an already-queued track (`addToQueue` now checks queue growth and notifies cleanly), fixed duplicate `video_id` insertion inside a single batch in `QueueManager::append_tracks`, persisted `savedStartOffset` in `PlaybackSessionStore` so queues larger than 80 tracks restore at the exact index after process recreation, and resolved all `cargo clippy` warnings.

## [0.3.0] - 2027-01-01

### Added
- **Featured Top Result card in Search:** Adaptive `Top Result` card (*Original*, *Material You*, or *Liquid Glass*) with quick play action, plus per-category **«Ver todo»** (*See all*) shortcuts and direct infinite continuation in *All*.
- **Instant progressive lyrics provider picker:** New `probe_lyrics_provider` engine endpoint with per-provider in-memory `LyricsCache` and bounded `4.5 s` timeout so the provider selector opens immediately and updates each row independently as soon as it responds.

### Changed
- **60/120 Hz lyrics & syllable focus:** Replaced 80 ms / 500 ms polling with `withFrameNanos` frame-rate interpolation and instant seek detection, progressive character-by-character smoothstep karaoke sweep with soft vocal glow and constant `FontWeight.Bold` width, GPU `graphicsLayer` line scaling without layout reflow, and centered `animateScrollBy` auto-scrolling that pauses for `2.2 s` on manual user scroll.
- **Smarter search & relevance ranking:** Parallel `All + Songs` fetching in *All* to surface complete studio tracks, accent- and punctuation-insensitive relevance scoring that prioritizes exact title/artist matches while penalizing unrequested noise (*karaoke*, *8D*, *sped up*, *tribute*, *ringtone*), filtering of podcasts/episodes/profiles, cleaner artist/duration parsing in `BrowseCard.toTrack()`, and parallel `.ttml` + `.lrc` lookup on LRC.red.
- **Zero-wait Library startup:** Pre-warms `AppScreenCache` at launch from local SQLite (`< 5 ms`) and syncs Google *Likes*, *Playlists*, and *History* concurrently via `async`, rendering local items immediately inside `LibraryScreen` with optimistic *Like* updates.

### Fixed
- **Search suggestions jump while typing:** Fixed `OutlinedTextField` container height and `40.dp` clear-button slot (removing `animateContentSize` vertical padding shifts), switched suggestion entry to pure fade transitions, anchored autocomplete rows by slot (`sug_slot_$idx`) with matched-query highlighting, and fixed the InnerTube *Playlists* search filter parameter.

## [0.2.1] - 2026-12-31

### Fixed
- **Localized release-notes extraction:** Anchored `<details>` and `<summary>` block matching to full lines so inline code mentions (such as `` `<details>` ``) never corrupt the Spanish or English changelog section.
- **Inline code preservation:** HTML tags mentioned inside backticks are preserved when stripping raw markup from release notes.

## [0.2.0] - 2026-12-31

### Added
- **In-app version changelog dialog:** Added **«Novedades de esta versión»** under *Settings → About*, fetching the current release notes from GitHub Releases (with offline fallback) inside an adaptive scrollable dialog matching your active theme (*Original*, *Material You*, or *Liquid Glass*).
- **Full repository changelog link:** Added **«Ver changelog completo en GitHub»** under *Settings → About*, opening `CHANGELOG.es.md` or `CHANGELOG.md` according to the device locale.

### Changed
- **Native rich-text release notes:** Both the *About* updater card, the startup auto-update dialog, and the in-app changelog dialog now parse bilingual GitHub Release bodies into structured sections with colored badges, real **bold**, *italic*, and `inline code` styling, hanging-indent bullets, and clean truncation with no raw `<details>`, HTML alerts, Markdown markers, or mid-word cuts.

## [0.1.1] - 2026-12-31

### Added
- **Bidirectional Likes sync:** Imports Google YouTube Music liked songs (`VLLM`) into local SQLite on startup and library refresh, keeping the player heart/star indicator accurate across sessions.
- **Full remote playlist management:** Remove individual tracks from your Google playlists and delete your own Google playlists (with confirmation dialog) directly from the app.
- **Pull-to-refresh in Library:** Swipe down on *Likes*, *Playlists*, or *History* to sync with Google immediately.
- **Automatic update check schedule:** Choose **Daily**, **Weekly**, **Monthly**, or **Manual only** under *Settings → About*, with an in-app update dialog featuring release notes, download progress, and *Skip / Later* actions.
- **Multi-scheme Google Auth signing:** Added `SAPISID1PHASH` and `SAPISID3PHASH` alongside `SAPISIDHASH` in `Authorization` headers.

### Fixed
- **Play history live updates & ordering:** Playing a track (including resuming a session-restored track) now updates local SQLite and `Library → History` immediately, merging local and Google history so your most recently played track always appears at the top (`#1`).
- **Google watch history reporting:** Fetches `videostatsPlaybackUrl` and `videostatsWatchtimeUrl` via an authenticated `WEB_REMIX` player call (without affecting fast `IOS_PRODUCER` audio streaming) and sends clean `playback` / `watchtime` pings (10 s & 30 s) without duplicating query parameters.
- **Unliked songs cache protection:** Tracks unliked during a session no longer reappear from stale remote cache responses.
- **Playlist & history parser compatibility:** Expanded `parse_remote_history` (`itemSectionRenderer`, two-column layouts) and `parse_playlist` (`musicResponsiveHeaderRenderer`, single-column `musicShelfRenderer`).
- **Clear local history:** Clearing history in *Settings* now resets the in-memory Library cache immediately and is also accessible from *Library → History*.

## [0.1.0] - 2026-12-31

### Added
- Initial public release of **Rust Music** (`com.rustmusic.app`).
- **Rust core (`ytmusic_core`)** exposed via UniFFI (`0.28.3`) for Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`) with InnerTube browsing, search, radio, stream resolution, multi-provider lyrics, queue management, and SQLite storage.
- **3 live visual styles:**
  - *Liquid Glass* (real-time backdrop blur with Haze).
  - *Material You Expressive* (Android 17–18 stadium pills, morphing play/pause button, split-track sliders, dynamic cover palette).
  - *Original* (7 background themes & 8 accent colors).
- **Apple Music-style full-bleed cover** with seamless outward progressive blur, adjustable cover height, and adjustable fade extension.
- **9 lyrics providers** with word-by-word karaoke support (TTML, Apple Music JSON, NetEase YRC, enhanced LRC), provider status checker, and manual search with full-lyrics preview.
- **4 organized Home sub-tabs** (*Para ti*, *Mixes*, *Vídeos*, *Explorar*) with infinite scroll, pull-to-refresh, and per-shelf layout options (*Grid* or *4-Row horizontal*).
- **Live search predictions** while typing (`throttle-latest`), instant local matches, compact recommendations, and configurable recent search count.
- **Queue management** with drag-handle (`≡`) reorder, configurable swipe left/right actions, long-press context menu, and song details dialog.
- **Persistent MiniPlayer** across app restarts with 1–3 customizable quick-action buttons.
- **Performance & playback:** Autoplay radio continuation, configurable LRU disk cache (150 MB – 2 GB), and background preloading (0–5 upcoming tracks + lyrics).
- **Google Account sign-in** via WebView cookie extraction and `SAPISIDHASH` authentication.
- **About section & in-app updater** powered by GitHub Releases.

[0.4.0]: https://github.com/como-cuando-que/rust-music/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/como-cuando-que/rust-music/compare/v0.2.1...v0.3.0
[0.2.1]: https://github.com/como-cuando-que/rust-music/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/como-cuando-que/rust-music/compare/v0.1.1...v0.2.0
[0.1.1]: https://github.com/como-cuando-que/rust-music/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/como-cuando-que/rust-music/releases/tag/v0.1.0
