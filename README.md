<div align="center">

<img src="assets/logo.svg" alt="Rust Music Logo" width="112" height="112" />

<h1>Rust Music</h1>

<p><strong>A fast, native Android YouTube Music client powered by a Rust core, real-time Liquid Glass, and Material You Expressive.</strong></p>

<p>
  <strong>🇺🇸 English</strong> &nbsp;·&nbsp; <a href="README.es.md">🇪🇸 Español</a>
</p>

<p>
  <a href="https://github.com/como-cuando-que/rust-music/releases/latest">
    <img src="https://img.shields.io/github/v/release/como-cuando-que/rust-music?style=for-the-badge&color=FF0033&labelColor=0D1117" alt="Latest release" />
  </a>
  <a href="https://github.com/como-cuando-que/rust-music/releases">
    <img src="https://img.shields.io/github/downloads/como-cuando-que/rust-music/total?style=for-the-badge&color=2979FF&labelColor=0D1117" alt="Total downloads" />
  </a>
  <a href="https://github.com/como-cuando-que/rust-music/stargazers">
    <img src="https://img.shields.io/github/stars/como-cuando-que/rust-music?style=for-the-badge&color=FFB300&labelColor=0D1117" alt="GitHub stars" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/github/license/como-cuando-que/rust-music?style=for-the-badge&color=00C853&labelColor=0D1117" alt="License GPL-3.0" />
  </a>
</p>

<p>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Rust-ytmusic__core-CE422B?style=flat-square&logo=rust&logoColor=white" alt="Rust Core" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/UniFFI-0.28.3-6E56CF?style=flat-square" alt="UniFFI" />
</p>

<p>
  <a href="#-features">Features</a> &nbsp;·&nbsp;
  <a href="#-download--updates">Download</a> &nbsp;·&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;·&nbsp;
  <a href="#-lyrics-providers">Lyrics</a> &nbsp;·&nbsp;
  <a href="#-architecture">Architecture</a> &nbsp;·&nbsp;
  <a href="#-building-from-source">Build</a> &nbsp;·&nbsp;
  <a href="#-credits">Credits</a>
</p>

</div>

---

> [!NOTE]
> **Rust Music** is an independent, open-source project and is **not affiliated with, endorsed by, or sponsored by Google LLC or YouTube**. It uses only public YouTube Music/InnerTube endpoints and public lyrics catalogs without bypassing DRM or paid subscription features.

---

## ✨ Features

### 🎨 Three Live Visual Styles
Switch instantly between three distinct aesthetics from **Settings → Personalization & Appearance** without restarting:
- **Liquid Glass** — Real-time backdrop blur powered by **Haze**, smoked translucent controls, specular rims, and deep album-art ambiance.
- **Material You Expressive (Android 17–18 inspired)** — Stadium-pill navigation bar and chips (`CircleShape`), floating rounded MiniPlayer, elastic shape-morphing Play/Pause button, split-track expressive sliders, and dynamic cover-art color palettes.
- **Original** *(default on fresh install)* — Crisp classic dark theme with **7 background themes** (*AMOLED*, *Charcoal*, *Slate*, *Midnight Blue*, *Night Purple*, *Forest Green*, *Dark Burgundy*) and **8 accent colors**.

### 🎧 Full-Bleed Player, Animated Covers & Smart Queue
- **Apple Music-style full-bleed cover & animated artwork:** Seamless **outward progressive variable blur** (no inward cropping, no separating seam) with adjustable **cover height** and **fade extension**, plus optional silent looping **HLS animated album covers** (`1:1` square & `3:4` tall) powered by `media3-exoplayer-hls` with a *Wi-Fi only* option.
- **Gesture-first controls:** Swipe horizontally on the cover to skip tracks; swipe down to minimize; swipe up to open the queue.
- **Power queue management:** Drag-handle (`≡`) reordering, customizable left/right swipe actions (*Remove*, *Play next*, *Toggle like*), long-press context menu, and song details dialog.
- **Persistent MiniPlayer:** Remembers your last queue, track, and position across app restarts, with **1–3 customizable quick-action buttons**.
- **Playback engine & gapless audio:** Built on **Media3 / ExoPlayer** with background `MediaSessionService`, native **WebM/Opus (`itag 251`) gapless playback** (plus safe AAC start-padding trimming and aggressive `2 MB` next-track preloading), automatic **studio/album audio priority** over official music videos, in-player **audio output device switcher** (phone speaker, Bluetooth, wired/USB, system panel), automatic radio continuation (*Autoplay*), configurable **LRU audio disk cache (150 MB – 2 GB)**, and adaptive **performance mode** (*Auto*, *Low-end*, *Full*) that respects system animation scales.

### 🎤 Multi-Provider Lyrics & Karaoke
- Supports **word-by-word / syllable karaoke** (TTML, Apple Music JSON, NetEase YRC, enhanced LRC) with adjustable font size.
- **Provider status checker:** Shows exactly which sources returned lyrics and which didn't for the current song.
- **Manual lyrics search** with editable title/artist, result list, and scrollable **full-lyrics preview** before applying.
- Reorder and enable/disable providers freely from **Settings → Lyrics & Sources**.

### 🧭 Home, Live Search & Google Account Sync
- **4 organized Home sub-tabs** (*For You*, *Mixes*, *Videos*, *Explore*) with infinite scroll, pull-to-refresh, and **per-shelf layout selection** (*Cards* or *4-Row horizontal carousel*).
- **Live predictions while typing** (`throttle-latest`, zero-latency local matches + live remote suggestions), compact downward recommendations, and configurable recent search count.
- **Optional Google Account Sync** via WebView session cookies (`SAPISIDHASH` / `SAPISID1PHASH` / `SAPISID3PHASH`):
  - Personalized recommendations and Home feeds.
  - **Bidirectional Likes sync** (`VLLM` ↔ local SQLite) so the player heart/star stays accurate.
  - **Real-time play history** (local + remote `FEmusic_history` reporting with `playback` / `watchtime` pings) keeping the latest played track at `#1`.
  - **Full remote playlist management:** create, add tracks, remove tracks, and delete your own Google playlists with confirmation.

### 🔄 Built-in Automatic In-App Updater
- Checks **GitHub Releases** automatically on a configurable schedule (**Every 12 h**, **Daily**, **Weekly**, **Monthly**, or **Custom** `12 h`–`30 days`) or **manually on demand** from *Settings → About*, using strict **SemVer** comparison (`v0.6.0 > v0.5.2`) and persisted **HTTP `ETag`** release caching (`304 Not Modified`).
- Prompts automatically when a newer version is available with **Download** (live progress bar + in-place installer) or **Remind later** (24-hour snooze), and displays a concise **"What's New"** summary once after upgrading.

### 📥 Complete Offline Downloads & Smart Local Playlist
- **Full offline bundle:** downloads audio, HD cover art, synced/karaoke **lyrics** (`offline_lyrics` SQLite table), and **animated album covers** (direct AVC SDR `.mp4`) into dedicated storage (`filesDir/downloads/`) outside the LRU cache for true zero-network playback and an `OFFLINE` badge.
- **Reactive offline Home mode:** when disconnected, *Home* shows an *Offline* indicator and renders your downloaded tracks in the same shelf layout (*4-Row List* / *Cards*), refreshing automatically when internet returns.
- **Exclusive local playlist pinned first:** optional automatic downloads target a local-only playlist (**«Descargas»**, pinned at the top of *Library → Playlists* and never uploaded to Google) with a configurable minimum limit of **50 tracks and up** (`50`–`500` presets or custom `≥ 50`).
- **Taste-driven selection & daily renewal:** pulls from your **Likes** and **most-played tracks**, with an optional **«Blend with recommendations»** toggle (off by default) and flexible regeneration schedules (*Never / Daily / Weekly / Biweekly / Monthly*) choosing whether to **keep your manual downloads** or **wipe the entire list**.

---

## 📥 Download & Updates

<div align="center">
  <a href="https://github.com/como-cuando-que/rust-music/releases/latest">
    <img src="https://img.shields.io/badge/Download%20Latest%20APK-GitHub%20Releases-FF0033?style=for-the-badge&logo=github&logoColor=white" alt="Download Latest APK" />
  </a>
</div>

1. Download the latest `RustMusic-vX.Y.Z.apk` from [**Releases**](https://github.com/como-cuando-que/rust-music/releases/latest).
2. Install it on any **Android 8.0+** device (`arm64-v8a`, `armeabi-v7a`, or `x86_64` — universal APK).
3. Future updates are detected automatically on your chosen interval (**12 h**, daily, weekly, monthly, or custom) or manually from *Settings → About* (with **Download** / **Remind later** prompts inside the app).

---

## 🎤 Lyrics Providers

| Provider | Type | Sync Support | Configuration |
| :--- | :--- | :--- | :--- |
| **PaxSenix • Apple Music** | Public | Word / Syllable Karaoke | Ready out of the box |
| **LRC.red • BetterLyrics** | Public | TTML / Synced LRC (via ISRC) | Ready out of the box |
| **LRCLIB** | Public | Line-synced & Plain | Ready out of the box |
| **KuGou Music** | Public | Line-synced LRC | Ready out of the box |
| **NetEase 163** | Public | Karaoke YRC & LRC | Ready out of the box |
| **YouTube Music** | Public | Plain text | Ready out of the box |
| **BetterLyrics API** | Optional | TTML / Word-synced | Self-hosted URL / `X-API-Key` |
| **SimpMusic** | Optional | Synced LRC | Self-hosted instance URL |
| **PaxSenix • Spotify / Musixmatch** | Optional | Synced / Plain | Bearer API key |

---

<details>
<summary><h2>🏗️ Architecture</h2></summary>

```mermaid
flowchart LR
    UI["Android UI<br/>(Kotlin • Jetpack Compose<br/>Haze • Material 3 Expressive)"]
    Media["Media3 / ExoPlayer<br/>(PlaybackService • LRU Cache<br/>Track Preloader)"]
    Bridge["UniFFI 0.28.3<br/>(Generated Kotlin Bindings)"]
    Core["Rust Core (ytmusic_core)"]
    IT["InnerTube Client<br/>(Reqwest + rustls<br/>SAPISIDHASH 1P/3P)"]
    Lyrics["9-Provider Lyrics Engine<br/>(Tokio Concurrent Probe)"]
    DB["SQLite Storage<br/>(rusqlite bundled)"]
    Queue["Thread-Safe Queue"]

    UI <--> Bridge
    UI <--> Media
    Media <--> Bridge
    Bridge <--> Core
    Core --- IT
    Core --- Lyrics
    Core --- DB
    Core --- Queue
```

- **`rust/` (`ytmusic_core`)** — InnerTube client, multi-scheme `SAPISIDHASH` authentication, JSON parsers, audio stream resolver (`IOS_PRODUCER` primary with fallbacks), Apple Music public HLS motion artwork resolver, concurrent 9-provider lyrics engine, queue manager, and local SQLite persistence (including offline downloads metadata).
- **`android/` (`com.rustmusic.app`)** — Jetpack Compose UI tuned for 120 Hz scrolling, custom `LiquidGlass` and Material 3 Expressive components, `MediaSessionService`, `TrackDownloadManager` + `OfflineAwareDataSource`, HLS `TextureView` animated cover layer, LRU audio cache, and SemVer GitHub Releases updater (`AppUpdater`).
- **`scripts/`** — PowerShell scripts for cross-compiling `libytmusic_core.so` (16 KB page-size aligned) and regenerating UniFFI Kotlin bindings.

</details>

<details>
<summary><h2>🛠️ Building from Source</h2></summary>

### Prerequisites
- **Rust** (`rustup`) with Android targets: `aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`
- **Android NDK** (configured for `scripts/build-rust-android.ps1`)
- **JDK 17** and **Android SDK** (API 35)

### Build Steps (Windows / PowerShell)

```powershell
# 1. Cross-compile Rust core (.so for 3 ABIs) and generate UniFFI Kotlin bindings
.\scripts\build-rust-android.ps1

# 2. Build Android release APK (minified with R8)
cd android
.\gradlew.bat assembleRelease
```

The APK will be generated at:
```text
android\app\build\outputs\apk\release\app-release.apk
```

### Run Rust Tests

```powershell
cd rust
cargo test
```

### Install via ADB

```powershell
adb install -r android\app\build\outputs\apk\release\app-release.apk
```

</details>

---

## 🤝 Contributing

Contributions, bug reports, and feature ideas are warmly welcome!
- Found a bug? Open a [**Bug Report**](https://github.com/como-cuando-que/rust-music/issues/new?template=bug_report.yml).
- Have an idea? Submit a [**Feature Request**](https://github.com/como-cuando-que/rust-music/issues/new?template=feature_request.yml).
- Want to contribute code? Fork the repo, make your changes, verify `cargo test` and `assembleRelease`, and open a Pull Request.

If you enjoy **Rust Music**, consider leaving a **⭐ Star** on GitHub — it really helps the project grow!

---

## 🙏 Credits

- **Creator & Maintainer:** [@como-cuando-que](https://github.com/como-cuando-que)
- **Engineering & Implementation Assistance:** Antigravity (Google DeepMind)
- **Core Stack:** [Rust](https://www.rust-lang.org/), [UniFFI](https://mozilla.github.io/uniffi-rs/), [Tokio](https://tokio.rs/), [Reqwest](https://github.com/seanmonstar/reqwest), [Rusqlite](https://github.com/rusqlite/rusqlite), [Kotlin](https://kotlinlang.org/), [Jetpack Compose](https://developer.android.com/compose), [Material 3](https://m3.material.io/), [AndroidX Media3](https://developer.android.com/media/media3), [Haze](https://github.com/chrisbanes/haze), [Coil](https://coil-kt.github.io/coil/), and [OkHttp](https://square.github.io/okhttp/).
- **Public Lyrics Providers:** PaxSenix, LRC.red / BetterLyrics, LRCLIB, KuGou Music, NetEase 163, and YouTube Music.

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0** — see the [LICENSE](LICENSE) file for details.
