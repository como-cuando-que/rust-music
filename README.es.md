<div align="center">

<img src="assets/logo.svg" alt="Logo de Rust Music" width="112" height="112" />

<h1>Rust Music</h1>

<p><strong>Cliente nativo de YouTube Music para Android con núcleo en Rust, Liquid Glass en tiempo real y Material You Expressive.</strong></p>

<p>
  <a href="README.md">🇺🇸 English</a> &nbsp;·&nbsp; <strong>🇪🇸 Español</strong>
</p>

<p>
  <a href="https://github.com/como-cuando-que/rust-music/releases/latest">
    <img src="https://img.shields.io/github/v/release/como-cuando-que/rust-music?style=for-the-badge&color=FF0033&labelColor=0D1117" alt="Última versión" />
  </a>
  <a href="https://github.com/como-cuando-que/rust-music/releases">
    <img src="https://img.shields.io/github/downloads/como-cuando-que/rust-music/total?style=for-the-badge&color=2979FF&labelColor=0D1117" alt="Descargas totales" />
  </a>
  <a href="https://github.com/como-cuando-que/rust-music/stargazers">
    <img src="https://img.shields.io/github/stars/como-cuando-que/rust-music?style=for-the-badge&color=FFB300&labelColor=0D1117" alt="Estrellas en GitHub" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/github/license/como-cuando-que/rust-music?style=for-the-badge&color=00C853&labelColor=0D1117" alt="Licencia GPL-3.0" />
  </a>
</p>

<p>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Rust-ytmusic__core-CE422B?style=flat-square&logo=rust&logoColor=white" alt="Núcleo Rust" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/UniFFI-0.28.3-6E56CF?style=flat-square" alt="UniFFI" />
</p>

<p>
  <a href="#-características">Características</a> &nbsp;·&nbsp;
  <a href="#-descarga-y-actualizaciones">Descarga</a> &nbsp;·&nbsp;
  <a href="CHANGELOG.es.md">Cambios</a> &nbsp;·&nbsp;
  <a href="#-proveedores-de-letras">Letras</a> &nbsp;·&nbsp;
  <a href="#-arquitectura">Arquitectura</a> &nbsp;·&nbsp;
  <a href="#-compilar-desde-cero">Compilar</a> &nbsp;·&nbsp;
  <a href="#-créditos">Créditos</a>
</p>

</div>

---

> [!NOTE]
> **Rust Music** es un proyecto independiente de código abierto y **no está afiliado, avalado ni patrocinado por Google LLC ni por YouTube**. Utiliza únicamente endpoints públicos de YouTube Music/InnerTube y catálogos públicos de letras sin eludir DRM ni funciones de pago.

---

## ✨ Características

### 🎨 Tres estilos visuales en vivo
Cambia al instante entre tres estilos desde **Ajustes → Personalización y apariencia** sin reiniciar la app:
- **Liquid Glass** — Desenfoque en tiempo real con **Haze**, controles translúcidos esmerilados, bordes especulares y fondo difuminado dinámico de la carátula.
- **Material You Expressive (inspirado en Android 17–18)** — Barra inferior y chips tipo píldora (`CircleShape`), mini-reproductor flotante, botón *Play/Pausa* con *shape morphing* elástico, *split-track sliders* y paleta dinámica extraída de la portada.
- **Original** *(predeterminado al instalar)* — Tema oscuro clásico con **7 colores de fondo** (*Negro AMOLED*, *Gris Carbón*, *Gris Pizarra*, *Azul Medianoche*, *Púrpura Nocturno*, *Verde Bosque*, *Borgoña Oscuro*) y **8 colores de acento**.

### 🎧 Reproductor a pantalla completa, carátulas animadas y cola inteligente
- **Portada completa y carátulas animadas estilo Apple Music:** **difuminado progresivo continuo hacia afuera** (sin comerse la imagen ni dejar línea divisoria), con **altura** y **extensión** ajustables, más **portadas animadas HLS en silencio** (`1:1` cuadrada y `3:4` vertical) mediante `media3-exoplayer-hls` con opción *solo con Wi-Fi*.
- **Controles por gestos:** desliza a los lados sobre la portada para cambiar de canción; desliza hacia abajo para minimizar y hacia arriba para abrir la cola.
- **Gestión avanzada de cola:** reordenar arrastrando el asa (`≡`), acciones configurables al deslizar izquierda/derecha (*Quitar*, *Reproducir a continuación*, *Me gusta*), menú contextual y diálogo de detalles.
- **Mini-reproductor persistente:** conserva la última canción, posición y cola al cerrar la app, con **1 a 3 botones personalizables**.
- **Motor de audio y reproducción sin pausas (Gapless):** basado en **Media3 / ExoPlayer** con `MediaSessionService` en segundo plano, **reproducción continua sin pausas vía WebM/Opus (`itag 251`)** (más recorte seguro de silencio AAC y precarga inmediata de `2 MB`), **prioridad automática de audio de estudio/álbum** sobre videoclips oficiales, **selector de salida de audio** en el reproductor (altavoz, Bluetooth, cable/USB y panel del sistema), reproducción automática (*Autoplay*), **caché LRU en disco configurable (150 MB – 2 GB)** y **modo de rendimiento adaptable** (*Automático*, *Fluidez*, *Efectos completos*).

### 🎤 Letras multiproveedor y karaoke
- Soporte de **karaoke palabra por palabra / sílaba** (TTML, Apple Music JSON, NetEase YRC y LRC mejorado) con tamaño de fuente ajustable.
- **Estado de proveedores:** muestra claramente qué fuentes encontraron letra y cuáles no para la canción actual.
- **Búsqueda manual de letras** con título/artista editable, lista de resultados y **vista previa completa** antes de aplicarla.
- Activa, desactiva y reordena las fuentes desde **Ajustes → Letras y fuentes**.

### 🧭 Inicio, búsqueda en vivo y sincronización con Google
- **4 subpestañas organizadas en Inicio** (*Para ti*, *Mixes*, *Vídeos*, *Explorar*) con scroll infinito, recarga deslizando (*pull-to-refresh*) y diseño configurable por apartado (*Cuadros* o *Lista de 4*).
- **Predicciones en vivo mientras escribes** (`throttle-latest`, coincidencias locales al instante + sugerencias remotas), recomendaciones compactas y límite configurable de búsquedas recientes.
- **Cuenta de Google opcional** vía WebView (`SAPISIDHASH` / `SAPISID1PHASH` / `SAPISID3PHASH`):
  - Recomendaciones y feed de Inicio personalizados.
  - **Sincronización bidireccional de Me gusta** (`VLLM` ↔ SQLite local) para mantener el estado correcto en el reproductor.
  - **Historial en tiempo real** (local + remoto `FEmusic_history` mediante pings `playback` / `watchtime`), mostrando lo recién escuchado siempre de **#1**.
  - **Gestión completa de playlists de Google:** crear, añadir canciones, quitar canciones y eliminar playlists propias con confirmación.

### 🔄 Actualizador automático integrado desde la app
- Comprueba **GitHub Releases** automáticamente según el intervalo que elijas (**Cada 12 h**, **Diario**, **Semanal**, **Mensual** o **Personalizado** de `12 h` a `30 días`) o **manualmente** desde *Ajustes → Acerca de*, con comparación **SemVer** (`v0.6.0 > v0.5.2`) y caché persistida **HTTP `ETag`** (`304 Not Modified`).
- Muestra un aviso cuando hay una nueva versión con opciones **Descargar** (barra de progreso en vivo e instalador integrado) o **Recordar más tarde** (24 h), además de un resumen corto **«Qué hay de nuevo»** al abrir la app tras actualizar.

### 📥 Descargas offline completas y playlist local inteligente
- **Paquete completo sin conexión:** guarda audio, carátula HD, **letras sincronizadas/karaoke** (`offline_lyrics` en SQLite) y **carátulas animadas** (`.mp4` AVC SDR directo) fuera de la caché LRU (`filesDir/downloads/`) para reproducción real sin internet con insignia `OFFLINE`.
- **Inicio sin conexión automático:** al perder internet, *Inicio* muestra un indicador **Sin conexión** y presenta tus canciones descargadas en el mismo formato de estanterías (*Lista de 4* / *Cuadros*), actualizándose solo al reconectar.
- **Playlist local exclusiva fijada arriba:** las descargas automáticas se gestionan en una playlist **100% local («Descargas»)**, fijada al inicio de *Biblioteca → Playlists* y con límite mínimo configurable desde **50 canciones hacia arriba** (`50`–`500` o personalizado `≥ 50`).
- **Selección por gustos y renovación diaria:** usa tus **Me gusta** y **canciones más reproducidas**, con opción **«Combinar con recomendaciones»** (desactivada por defecto) y regeneración (*Nunca / Diaria / Semanal / Cada 15 días / Mensual*) eligiendo si **conservar tus descargas propias** o **borrar toda la lista**.

---

## 📥 Descarga y actualizaciones

<div align="center">
  <a href="https://github.com/como-cuando-que/rust-music/releases/latest">
    <img src="https://img.shields.io/badge/Descargar%20%C3%BAltimo%20APK-GitHub%20Releases-FF0033?style=for-the-badge&logo=github&logoColor=white" alt="Descargar último APK" />
  </a>
</div>

1. Descarga el último archivo `RustMusic-vX.Y.Z.apk` desde [**Releases**](https://github.com/como-cuando-que/rust-music/releases/latest).
2. Instálalo en cualquier dispositivo **Android 8.0+** (`arm64-v8a`, `armeabi-v7a` o `x86_64` — APK universal).
3. Las futuras actualizaciones se detectan automáticamente según el intervalo elegido (**12 h**, diario, semanal, mensual o personalizado) o manualmente desde *Ajustes → Acerca de* (con aviso para **Descargar** o **Recordar más tarde** dentro de la app).

---

## 🎤 Proveedores de letras

| Proveedor | Tipo | Sincronización | Configuración |
| :--- | :--- | :--- | :--- |
| **PaxSenix • Apple Music** | Público | Karaoke palabra / sílaba | Listo sin configurar |
| **LRC.red • BetterLyrics** | Público | TTML / LRC (vía ISRC) | Listo sin configurar |
| **LRCLIB** | Público | Por línea y texto plano | Listo sin configurar |
| **KuGou Music** | Público | LRC sincronizado | Listo sin configurar |
| **NetEase 163** | Público | Karaoke YRC y LRC | Listo sin configurar |
| **YouTube Music** | Público | Texto plano | Listo sin configurar |
| **BetterLyrics API** | Opcional | TTML / Por palabra | URL propia / `X-API-Key` |
| **SimpMusic** | Opcional | LRC sincronizado | URL de instancia propia |
| **PaxSenix • Spotify / Musixmatch** | Opcional | Sincronizada / Plana | API key Bearer |

---

<details>
<summary><h2>🏗️ Arquitectura</h2></summary>

```mermaid
flowchart LR
    UI["Interfaz Android<br/>(Kotlin • Jetpack Compose<br/>Haze • Material 3 Expressive)"]
    Media["Media3 / ExoPlayer<br/>(PlaybackService • Caché LRU<br/>Precarga de pistas)"]
    Bridge["UniFFI 0.28.3<br/>(Bindings Kotlin)"]
    Core["Núcleo Rust (ytmusic_core)"]
    IT["Cliente InnerTube<br/>(Reqwest + rustls<br/>SAPISIDHASH 1P/3P)"]
    Lyrics["Motor de Letras (9 fuentes)<br/>(Tokio concurrente)"]
    DB["SQLite local<br/>(rusqlite bundled)"]
    Queue["Cola thread-safe"]

    UI <--> Bridge
    UI <--> Media
    Media <--> Bridge
    Bridge <--> Core
    Core --- IT
    Core --- Lyrics
    Core --- DB
    Core --- Queue
```

- **`rust/` (`ytmusic_core`)** — Cliente InnerTube, autenticación multi-esquema `SAPISIDHASH`, parsers JSON, resolución de streams (`IOS_PRODUCER` primario con fallbacks), resolvedor público de carátulas animadas HLS (Apple Music), motor concurrente de 9 fuentes de letras, cola thread-safe y SQLite local (incluyendo metadatos de descargas offline).
- **`android/` (`com.rustmusic.app`)** — UI en Jetpack Compose optimizada para 120 Hz, componentes `LiquidGlass` y Material 3 Expressive, `MediaSessionService`, `TrackDownloadManager` + `OfflineAwareDataSource`, capa de carátula animada HLS (`TextureView`), caché LRU y actualizador SemVer (`AppUpdater`).
- **`scripts/`** — Scripts PowerShell para compilar `libytmusic_core.so` (alineación de 16 KB) y regenerar bindings Kotlin de UniFFI.

</details>

<details>
<summary><h2>🛠️ Compilar desde cero</h2></summary>

### Requisitos
- **Rust** (`rustup`) con targets Android: `aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`
- **Android NDK** (configurado en `scripts/build-rust-android.ps1`)
- **JDK 17** y **Android SDK** (API 35)

### Pasos (Windows / PowerShell)

```powershell
# 1. Compilar núcleo Rust (.so para 3 ABIs) y generar bindings Kotlin (UniFFI)
.\scripts\build-rust-android.ps1

# 2. Compilar APK release (optimizado con R8)
cd android
.\gradlew.bat assembleRelease
```

El APK queda en:
```text
android\app\build\outputs\apk\release\app-release.apk
```

### Pruebas unitarias en Rust

```powershell
cd rust
cargo test
```

### Instalar vía ADB

```powershell
adb install -r android\app\build\outputs\apk\release\app-release.apk
```

</details>

---

## 🤝 Contribuir

¡Las contribuciones, reportes de bugs y sugerencias son bienvenidos!
- ¿Encontraste un error? Abre un [**Reporte de bug**](https://github.com/como-cuando-que/rust-music/issues/new?template=bug_report.yml).
- ¿Tienes una idea? Envía una [**Solicitud de función**](https://github.com/como-cuando-que/rust-music/issues/new?template=feature_request.yml).
- ¿Quieres enviar código? Haz fork, verifica `cargo test` y `assembleRelease`, y abre un Pull Request.

Si te gusta **Rust Music**, ¡deja una **⭐ Estrella** en GitHub para apoyar el proyecto!

---

## 🙏 Créditos

- **Creador y mantenedor:** [@como-cuando-que](https://github.com/como-cuando-que)
- **Asistencia de ingeniería e implementación:** Antigravity (Google DeepMind)
- **Tecnologías:** [Rust](https://www.rust-lang.org/), [UniFFI](https://mozilla.github.io/uniffi-rs/), [Tokio](https://tokio.rs/), [Reqwest](https://github.com/seanmonstar/reqwest), [Rusqlite](https://github.com/rusqlite/rusqlite), [Kotlin](https://kotlinlang.org/), [Jetpack Compose](https://developer.android.com/compose), [Material 3](https://m3.material.io/), [AndroidX Media3](https://developer.android.com/media/media3), [Haze](https://github.com/chrisbanes/haze), [Coil](https://coil-kt.github.io/coil/) y [OkHttp](https://square.github.io/okhttp/).
- **Fuentes públicas de letras:** PaxSenix, LRC.red / BetterLyrics, LRCLIB, KuGou Music, NetEase 163 y YouTube Music.

---

## 📄 Licencia

Este proyecto está bajo la licencia **GNU General Public License v3.0** — consulta el archivo [LICENSE](LICENSE) para más detalles.
