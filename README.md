# Rust Music (Android)

Cliente nativo de YouTube Music para Android con **núcleo en Rust** (`ytmusic_core`, expuesto vía **UniFFI**) e interfaz moderna en **Kotlin + Jetpack Compose + Media3/ExoPlayer** con reproducción en segundo plano.

> Versión actual: **`v0.1.1`** (`com.rustmusic.app`). Usa únicamente endpoints públicos de YouTube Music/InnerTube y catálogos públicos de letras sin eludir DRM ni funciones de pago.

## Características principales

- **3 estilos visuales intercambiables en vivo:**
  - **Liquid Glass:** efecto de cristal translúcido en tiempo real con **Haze** y difuminado profundo de portada.
  - **Material You Expressive (Android 17–18):** formas tipo píldora (`CircleShape`), radios amplios (`28–36 dp`), barra inferior flotante, *split-track sliders*, *shape morphing* en Play/Pausa y paleta dinámica extraída de la portada.
  - **Original:** diseño oscuro clásico personalizable con 7 temas de fondo (AMOLED, Gris Carbón, Azul Medianoche, etc.) y 8 colores de acento.
- **Reproductor completo:**
  - Portada completa estilo Apple Music con **difuminado continuo hacia afuera** (sin línea divisoria ni recorte hacia adentro), altura y extensión ajustables.
  - Gestos horizontales sobre la carátula para cambiar de canción y gestos verticales para minimizar / abrir la cola.
  - Reordenamiento en cola mediante asa (`≡`), acciones configurables al deslizar izquierda/derecha y menú contextual con detalles.
  - **Mini-reproductor persistente** entre reinicios de la app con 1–3 botones personalizables.
  - Reproducción automática (*Autoplay*), caché LRU de audio en disco (150 MB – 2 GB) y precarga configurable (0–5 canciones + letras).
- **Letras multiproveedor (9 fuentes):**
  - **PaxSenix • Apple Music**, **LRC.red • BetterLyrics**, **LRCLIB**, **KuGou Music**, **NetEase 163**, **YouTube Music**, más soporte opcional para **BetterLyrics API**, **SimpMusic** y **PaxSenix Spotify/Musixmatch**.
  - Soporte de **karaoke palabra por palabra**, indicador de qué fuentes encontraron letra y **búsqueda manual con vista previa completa**.
- **Inicio y Búsqueda mejorados:**
  - 4 subpestañas en Inicio (*Para ti*, *Mixes*, *Vídeos*, *Explorar*) con scroll infinito, recarga al deslizar y diseño configurable por apartado (*Cuadros* o *Lista de 4*).
  - **Predicciones en vivo mientras escribes**, historial siempre visible arriba (límite configurable en Ajustes) y recomendaciones compactas renovables.
- **Cuenta Google opcional:** sincronización bidireccional de recomendaciones, *Me gusta*, playlists (crear, añadir, quitar canciones y eliminar) e historial (local + remoto `FEmusic_history`) mediante `SAPISIDHASH` / `1P` / `3P`.
- **Apartado «Acerca de» y actualizador integrado:** comprueba nuevas versiones desde **GitHub Releases** de forma manual o **automática (diaria, semanal o mensual)**, descarga el APK con progreso y lanza el instalador del sistema.

## Arquitectura

- **`rust/` (`ytmusic_core`)** — Cliente InnerTube, autenticación `SAPISIDHASH`, parsers JSON, resolución de streams, motor de letras multiproveedor, cola thread-safe y SQLite local (`rusqlite`).
- **`android/` (`com.rustmusic.app`)** — Jetpack Compose, Material 3 Expressive, Haze, Coil, Media3/ExoPlayer, `PlaybackService`, caché LRU, `AppUpdater` y pantalla de `Ajustes`.
- **`scripts/`** — Scripts PowerShell para compilar `libytmusic_core.so` (`arm64-v8a`, `armeabi-v7a`, `x86_64`) con UniFFI y generar el APK Android.

## Compilar desde cero

```powershell
# 1. Compilar núcleo Rust y bindings Kotlin (UniFFI)
.\scripts\build-rust-android.ps1

# 2. Compilar APK release (Android)
cd android
.\gradlew.bat assembleRelease
```

El APK se genera en `android\app\build\outputs\apk\release\app-release.apk`.

## Pruebas del núcleo Rust

```powershell
cd rust
cargo test
# Prueba de integración en vivo (requiere internet):
cargo test test_live_innertube_end_to_end -- --ignored --nocapture
```

## Instalar vía ADB

```powershell
adb install -r android\app\build\outputs\apk\release\app-release.apk
```

## Créditos

- **Autor y mantenedor:** [como-cuando-que](https://github.com/como-cuando-que)
- **Asistencia de ingeniería:** Antigravity (Google DeepMind)
- **Tecnologías:** Rust, UniFFI, Tokio, Reqwest (`rustls`), Rusqlite, Kotlin, Jetpack Compose, Material 3, Media3/ExoPlayer, Haze, Coil y OkHttp.
- **Fuentes públicas de letras:** PaxSenix, LRC.red / BetterLyrics, LRCLIB, KuGou Music, NetEase 163 y YouTube Music.

Si te resulta útil el proyecto, ¡no olvides dejar una ⭐ en GitHub!
