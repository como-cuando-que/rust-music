# Historial de cambios (Changelog)

[🇺🇸 English](CHANGELOG.md) · **🇪🇸 Español**

Todos los cambios notables de **Rust Music** se documentan en este archivo.

El formato está basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/),
y este proyecto sigue [Versionado Semántico (SemVer)](https://semver.org/lang/es/).

## [0.6.0] - 2027-01-02

### Añadido
- **Reproducción sin pausas (Gapless Playback):** prioriza **WebM/Opus (`itag 251`)** vía `ANDROID_VR` con metadatos nativos Matroska `CodecDelay`/`DiscardPadding`, precarga temprana de la pista siguiente (`600 ms`, `2 MB` y pre-resolución de `StreamInfo` incluso con precarga en `0`) y un recortador ultraconservador de silencio digital de inicio (`GaplessSilenceTrimAudioProcessor`, `< -72 dBFS`, máx. `55 ms`) para flujos AAC de respaldo. Configurable en *Ajustes → Reproducción y cola*.
- **Priorizar audio de estudio / álbum sobre videos oficiales:** detecta `OMV`/`UGC` frente a `ATV` en InnerTube (`Track.is_video`), resuelve versiones limpias de estudio mediante `SearchFilter::Songs` con matching estricto sin falsos positivos (rechaza `Live`, `En vivo`, `Remix`, `Cover`, `Acoustic`, `Karaoke`, etc. no solicitados) y caché persistente en SQLite (`studio_track_map`, 30 días hits / 24 h fallos), además de asegurar cortes de álbum al abrir álbumes completos (`get_album` vía `OLAK5uy_...`). Configurable en *Ajustes → Reproducción y cola*.
- **Selector de salida de audio en el reproductor:** cambia entre **altavoz del teléfono**, **audífonos/parlantes Bluetooth**, **audífonos por cable/USB** o abre el **panel multimedia del sistema** directamente desde el reproductor a pantalla completa (`AudioOutputManager` + `SessionCommand` de Media3).
- **Modo de rendimiento adaptable (`Automático`, `Fluidez (Gama baja)`, `Efectos completos`):** detecta dispositivos con poca RAM (`isLowRamDevice` / `≤ 3.5 GB` / `≤ 4` núcleos) y la escala de animaciones del sistema Android (`ANIMATOR_DURATION_SCALE` / `TRANSITION_ANIMATION_SCALE`) para omitir animaciones, pausar carátulas animadas y rotación de placeholders, usar blur ligero y refrescar letras a `30 Hz` sin sombras por carácter, sin afectar equipos de gama media o alta. Disponible en *Ajustes → Interfaz y navegación*.
- **Resumen rápido «Qué hay de nuevo» tras actualizar:** muestra una ventana corta y cerrable una sola vez al abrir la app después de actualizar (omitida en instalaciones nuevas), manteniendo el changelog detallado en *Ajustes → Acerca de → Novedades de esta versión*.

### Cambiado
- **Apariencia predeterminada al instalar:** las instalaciones nuevas ahora inician en estilo **Original** por defecto (conservando la preferencia actual en instalaciones previas).
- **Búsqueda de letras más rápida (`LRC.red`, `KuGou`, `NetEase 163`):** obtención de `ISRC` en paralelo con caché en memoria en `LRC.red`, `https://` y descarte temprano por duración en `KuGou`, endpoint `cloudsearch/pc` con respaldo en `NetEase`, timeouts de `3.2 s` por paso HTTP y pre-sondeo completo de fuentes en segundo plano desde `TrackPreloader`.
- **Optimizaciones de scroll y memoria:** añadidas claves `key` y `contentType` en las listas/carruseles de `DetailScreens` y límite de caché de imágenes en RAM reducido al `15%` en hardware de gama baja.

### Corregido
- **Aperturas duplicadas de álbumes, artistas y playlists:** añadidos `navigateDetailSafe` (debounce de `420 ms`, verificación `Lifecycle.State.RESUMED`, `launchSingleTop = true` y bloqueo de ruta repetida), `popBackStackSafe` y `rememberDebouncedClick` en tarjetas.

## [0.5.2] - 2027-01-02

### Corregido
- **Bug de `HTTP 304 Not Modified` en el actualizador automático:** corregido `AppUpdater.checkForUpdates()` para no devolver «al día» en respuestas `304` tras reiniciarse la app y perderse el estado en RAM (lo que ocultaba versiones nuevas ya publicadas). Ahora los metadatos de la última release se persisten localmente (`cachedLatestReleaseJson` + `AppUpdater.hydrateFromCache()`) y solo se envía `If-None-Match` cuando existe caché válida.
- **Aviso inmediato al abrir y limpieza de posposiciones:** `YtMusicRoot` vuelve a mostrar el diálogo de actualización si existe una versión más reciente guardada y no pospuesta sin esperar al siguiente ciclo de red, limpia posposiciones obsoletas al actualizar o al aparecer una versión superior y reinicia la referencia al APK descargado si cambia el tag.
- **Manejo de límites de GitHub:** mensaje claro en español cuando GitHub responde `HTTP 403` o `429`.

### Añadido
- **Botón manual «Buscar actualizaciones ahora»:** añadido en *Ajustes → Acerca de* para omitir el intervalo automático y consultar GitHub Releases al instante.
- **Intervalo de verificación configurable:** conectado `UpdateCheckInterval` en *Ajustes → Acerca de* con **Cada 12 h**, **Diario**, **Semanal**, **Mensual** y **Personalizado** (`12 h` a `30 días` mediante `AdaptiveInTreeDialog` en el portal raíz).

## [0.5.1] - 2027-01-02

### Corregido
- **Crashes por recursión circular de `HazeState` (`Liquid Glass`):** añadido un **Portal Raíz de Modales** (`RootModalPortalState`) en `YtMusicRoot` junto con una guarda anti-recursión (`LocalActiveHazeSource`) para que los 9 diálogos `AdaptiveInTreeDialog` abiertos desde pantallas dentro de `NavHost` (*Renovar lista de descargas* dentro/fuera de la playlist y en *Ajustes*, *Novedades de esta versión*, *Fuente preferida fija*, *Límite personalizado* y *Crear / Eliminar playlists*) se proyecten fuera de `liquidGlassSource(mainHazeState)` con desenfoque real en vivo.
- **Detección inmediata y persistente de «Inicio sin conexión»:** `NetworkMonitor.onLost` marca desconexión al instante (con revalidación diferida de 400 ms para transiciones Wi-Fi ↔ Datos) y `AppScreenCache.isConfirmedOffline` mantiene *Inicio* en modo sin conexión al volver desde la playlist *Descargas* hasta que regrese internet.

### Cambiado
- **Apartados de *Inicio sin conexión* sin listas repetidas:** oculta los 4 chips online sin uso mientras no hay red y organiza tus descargas en 4 secciones realmente distintas apoyadas en SQLite (*Selección rápida sin conexión* barajada al deslizar para actualizar, *Tus favoritas descargadas*, *Mixes por artista en tu dispositivo* y *Álbumes y recién descargadas*). Exportado `get_most_played_tracks` en `ytmusic_core`.
- **Diseño de apartados en *Inicio* agrupado:** consolidada la lista larga de títulos dinámicos en *Ajustes → Interfaz y navegación* en **5 categorías fijas** (*Selección rápida y sugerencias*, *Volver a escuchar y favoritos*, *Mixes, radios y playlists*, *Vídeos musicales* y *Álbumes, tendencias y lanzamientos*).

## [0.5.0] - 2027-01-02

### Añadido
- **Descarga offline completa (audio + letras + carátula + carátula animada):** las descargas manuales y automáticas ahora guardan también las letras sincronizadas/karaoke en SQLite (`offline_lyrics`) y el archivo `.mp4` directo de la carátula animada (Apple Music AVC SDR) en `filesDir/downloads/animated/` para reproducción 100% sin conexión.
- **Modo «Inicio sin conexión» reactivo:** `NetworkMonitor` detecta la conectividad real en tiempo real. Al estar sin internet, *Inicio* muestra un banner indicador **Sin conexión** y presenta tus canciones descargadas en el mismo formato de estanterías (*Lista de 4* / *Cuadros* con portadas locales y cola offline continua); al volver la conexión se actualiza automáticamente y reanuda descargas pendientes.
- **Descargas automáticas por gustos y renovación diaria:** ahora prioriza tus *Me gusta* y *canciones más reproducidas* (`play_count DESC`), añade el interruptor opcional **«Combinar con recomendaciones»** (desactivado por defecto) e incorpora la opción de **renovación diaria** (*Nunca / Diaria / Semanal / Cada 15 días / Mensual*).
- **Carátula animada en el MiniPlayer:** cuando la pista actual tiene portada en movimiento (`.mp4` local o `.m3u8` remoto/caché), se muestra también en el reproductor minimizado usando un único decodificador de video activo a la vez entre `MiniPlayer` y `FullPlayerScreen`.
- **Actualizaciones automáticas con caché ETag:** se retiró la búsqueda manual en favor de comprobaciones automáticas cada 12 horas mediante HTTP condicional (`If-None-Match` / `304 Not Modified`), con aviso emergente de **Descargar** o **Recordar más tarde** (24 h).

### Cambiado
- **Cohesión visual total *in-tree* (`Liquid Glass`, `Material You`, `Original`):** sustituidos los `DropdownMenu`, `AlertDialog` y `Dialog` en sub-ventanas separadas por capas flotantes *in-tree* que muestrean `mainHazeState` / `playerHazeState` en vivo: menús de 3 puntos (`⋮` en *Inicio*, *Buscar* —añadido también al *Resultado principal*—, *Biblioteca*, *Playlists*, *Álbumes* y *Artistas*), submenús `•••` y Aleatorio/Repetir del reproductor, diálogos de cola/proveedores de letras, modales/chips/sliders (`LiquidGlassSlider`) de *Ajustes* e indicadores `PullToRefresh`.
- **Gestos adaptativos en la Cola del reproductor:** rediseñadas las píldoras al deslizar (*Quitar*, *Siguiente*, *Me gusta*), el estado de arrastre (`≡`) y el resaltado de la canción actual para armonizar con *Liquid Glass* (cristal esmerilado con halo sutil), *Material You Expressive* (`CircleShape` con transición `primaryContainer` → `primaryAccent`) y *Original*.
- **Ícono de la app idéntico al del repositorio:** actualizados `ic_launcher_background`, `ic_launcher_foreground`, `ic_launcher_monochrome` (Android 13+) e `ic_app_logo_full` replicando 1:1 el degradado y brillo superior de `assets/logo.svg`.
- **Playlist «Descargas» fijada al inicio:** ahora aparece siempre arriba del todo en *Biblioteca → Playlists*, antes de las listas de YouTube Music.

### Corregido
- **Franja negra superior en playlists, álbumes y artistas:** reemplazado el contenedor `Column` por un `Box` con degradado ambiental continuo desde `y = 0` teñido con la portada y flecha de retroceso flotante adaptable.
- **Regreso a raíz en las 4 pestañas:** rastreo de `activeTopLevelTab` en la pila de navegación para que pulsar *Inicio*, *Buscar*, *Biblioteca* o *Ajustes* desde cualquier sub-pantalla regrese a su raíz manteniendo resaltada la pestaña activa.
- **Avatar de Google en *Ajustes → Cuenta y datos*:** ahora muestra tu foto de perfil real tanto en la tarjeta principal de Ajustes como dentro de *Cuenta y datos*, corrige la URL de avatar en `normalize_thumb_url` (`=s256-c`) y refresca los datos del perfil en segundo plano (`refresh_account_info`).

## [0.4.0] - 2027-01-01

### Añadido
- **Descargas de música sin conexión (habilitadas por defecto):** descarga canciones individuales, álbumes y playlists completas desde el primer momento en almacenamiento dedicado (`filesDir/downloads/`) fuera de la caché LRU para que nunca se borren solas. Las pistas completadas se reproducen directamente desde disco (`OfflineAwareDataSource`) sin consumir red y muestran la insignia `OFFLINE`.
- **Playlist local exclusiva y descarga automática inteligente:** interruptor opcional en *Ajustes → Descargas y sin conexión* gestionado sobre una playlist **100% local y protegida («Descargas»)** que nunca se crea en Google. Permite elegir un límite desde **50 canciones hacia arriba** (`50, 75, 100, 150, 200, 300, 500` o valor personalizado `≥ 50`). Toda descarga manual se agrega automáticamente a esa lista (y promueve pistas `AUTO` a `Propia` para protegerlas); al ampliar el límite solo se descargan las restantes para completar la meta (`max(0, límite - total)`).
- **Regeneración de lista (conservar o borrar descargas propias):** borra y genera una lista nueva bajo demanda o programada (*Nunca / Semanal / Cada 15 días / Mensual*), eligiendo si **conservar tus descargas propias** o **borrar toda la lista** antes de rellenarla.
- **Carátulas animadas (Apple Music HLS):** nuevo módulo en Rust (`innertube/artwork.rs`) que resuelve streams `.m3u8` públicos (`1:1` cuadrada y `3:4` vertical) con caché en SQLite. Se reproducen en silencio en un `TextureView` (`media3-exoplayer-hls`) con fundido inferior estilo Apple Music solo mientras el reproductor está abierto, incluyendo opción *solo con Wi-Fi*.

### Cambiado
- **Núcleo Rust y precarga inteligente:** ampliado el runtime de Tokio de 2 a 4 hilos, añadidas migraciones no destructivas en SQLite para conservar múltiples artistas (`artists_json`) e `is_explicit` en *Me gusta*, *Historial* y *Playlists locales*, y actualizado `TrackPreloader` para omitir canciones ya descargadas y la precarga lineal con *Aleatorio* activo.
- **Protección de playlists locales:** añadido diálogo de confirmación antes de eliminar playlists locales en *Biblioteca* y protegida la playlist exclusiva *Descargas* contra borrado accidental.

### Corregido
- **Estabilidad de cola y sesiones:** corregido el desfase de índices entre Rust y ExoPlayer al intentar añadir una canción ya existente en la cola, corregida la deduplicación dentro del mismo lote en `QueueManager::append_tracks`, persistido `savedStartOffset` en `PlaybackSessionStore` para restaurar correctamente colas de más de 80 canciones tras recrearse el proceso y eliminadas todas las advertencias de `cargo clippy`.

## [0.3.0] - 2027-01-01

### Añadido
- **Tarjeta destacada en Búsqueda:** nueva tarjeta `Resultado principal` adaptable al estilo visual activo (*Original*, *Material You* o *Liquid Glass*) con reproducción rápida, botón **«Ver todo»** por categoría y paginación continua directa en *Todo*.
- **Selector de proveedores de letras instantáneo y progresivo:** nuevo método `probe_lyrics_provider` con caché en memoria por proveedor en `LyricsCache` y timeout acotado (`4.5 s`), abriendo el diálogo al instante y actualizando cada fuente de forma independiente apenas responde.

### Cambiado
- **Fluidez de letras a 60/120 Hz y enfoque por línea/sílaba:** reloj de interpolación por fotograma (`withFrameNanos`) sincronizado con el reproductor y detección inmediata de *seek*, barrido progresivo carácter por carácter (*smoothstep*) con resplandor vocal suave y peso constante (`FontWeight.Bold`) sin desplazamientos horizontales, escala GPU (`graphicsLayer`) sin reflujo de líneas y auto-scroll centrado (`animateScrollBy`) que respeta durante `2.2 s` el desplazamiento manual.
- **Búsqueda y relevancia mejoradas:** consulta paralela `All + Songs` en la pestaña *Todo* para enriquecer *Canciones* con pistas oficiales, ranking insensible a tildes y puntuación que prioriza coincidencias exactas y penaliza ruido no solicitado (*karaoke*, *8D*, *sped up*, *tributo*, *ringtone*), filtrado de podcasts/episodios/perfiles, extracción limpia de artista y duración en `BrowseCard.toTrack()` y descarga paralela `.ttml` + `.lrc` en LRC.red.
- **Carga instantánea de Biblioteca:** pre-calentamiento de `AppScreenCache` al iniciar la app desde SQLite local (`< 5 ms`) + sincronización paralela (`async`) de *Me gusta*, *Playlists* e *Historial* de Google, carga en 2 fases sin esperas en vacío y actualización optimista al marcar *Me gusta*.

### Corregido
- **Salto vertical en sugerencias al escribir:** altura fija en el contenedor de `OutlinedTextField` y su botón de limpiar (`40.dp`, sin cambios de padding vertical ni `animateContentSize`), transición limpia por *fade*, filas de autocompletado ancladas por posición (`sug_slot_$idx`) con resaltado del texto coincidente y corrección del parámetro de filtro InnerTube para *Playlists*.

## [0.2.1] - 2026-12-31

### Corregido
- **Extracción de notas en español:** anclados los bloques `<details>` y `<summary>` a líneas completas para evitar falsas coincidencias cuando las notas mencionan esas etiquetas en código en línea (como `` `<details>` ``).
- **Protección de código en línea:** las etiquetas HTML mencionadas dentro de comillas invertidas ya no se eliminan al limpiar el texto de las notas.

## [0.2.0] - 2026-12-31

### Añadido
- **Diálogo de novedades de la versión dentro de la app:** nueva opción **«Novedades de esta versión»** en *Ajustes → Acerca de* que muestra las notas de lanzamiento desde GitHub Releases (con respaldo sin conexión) en un diálogo adaptable al tema activo (*Original*, *Material You* o *Liquid Glass*).
- **Acceso al changelog completo:** nueva opción **«Ver changelog completo en GitHub»** en *Ajustes → Acerca de* que abre `CHANGELOG.es.md` o `CHANGELOG.md` según el idioma del dispositivo.

### Cambiado
- **Renderizado nativo enriquecido de notas de lanzamiento:** la tarjeta del actualizador en *Acerca de*, el aviso automático al abrir la app y el diálogo de novedades ahora muestran las notas bilingües de GitHub con etiquetas de sección en color, **negritas**, *cursivas* y `código` en línea reales, viñetas con sangría limpia y sin cortes a mitad de palabra, etiquetas `<details>`, avisos HTML ni sintaxis Markdown cruda.

## [0.1.1] - 2026-12-31

### Añadido
- **Sincronización bidireccional de Me gusta:** importa tus canciones con *Me gusta* de YouTube Music (`VLLM`) a SQLite local al abrir y refrescar la app, manteniendo sincronizado el corazón/estrella del reproductor.
- **Gestión completa de playlists de Google:** ahora puedes quitar canciones individuales de tus playlists de Google y eliminar tus propias playlists de Google (con diálogo de confirmación) directamente desde la app.
- **Recarga deslizando en Biblioteca (*pull-to-refresh*):** desliza hacia abajo en *Me gusta*, *Playlists* o *Historial* para sincronizar al instante con Google.
- **Frecuencia de comprobación automática de actualizaciones:** elige **Diaria**, **Semanal**, **Mensual** o **Solo manual** en *Ajustes → Acerca de*, con un aviso limpio al abrir la app cuando hay una nueva versión (botones *Descargar*, *Omitir* y *Luego*).
- **Firma de autenticación multi-esquema:** añade `SAPISID1PHASH` y `SAPISID3PHASH` junto a `SAPISIDHASH` en las cabeceras `Authorization`.

### Corregido
- **Historial de reproducción en vivo y orden correcto:** reproducir o reanudar una canción (incluso restaurada tras cerrar la app) actualiza SQLite y `Biblioteca → Historial` al instante, combinando historial local + Google para que lo más reciente aparezca siempre primero (`#1`).
- **Registro del historial en tu cuenta de Google:** obtiene `videostatsPlaybackUrl` y `videostatsWatchtimeUrl` mediante una llamada `player` autenticada de `WEB_REMIX` (sin afectar el audio rápido de `IOS_PRODUCER`) y envía pings limpios de `playback` y `watchtime` (10 s y 30 s) sin duplicar parámetros.
- **Caché de canciones desmarcadas:** las canciones a las que quitas *Me gusta* en la sesión ya no reaparecen por caché antigua de Google.
- **Compatibilidad de parsers de historial y playlists:** ampliado `parse_remote_history` (`itemSectionRenderer`, vistas de dos columnas) y `parse_playlist` (`musicResponsiveHeaderRenderer`, `musicShelfRenderer` de una columna).
- **Limpiar historial local:** al borrar el historial desde *Ajustes* se limpia también la caché en memoria de Biblioteca de inmediato, y ahora el botón *Limpiar* también está disponible en `Biblioteca → Historial`.

## [0.1.0] - 2026-12-31

### Añadido
- Primera versión pública de **Rust Music** (`com.rustmusic.app`).
- **Núcleo en Rust (`ytmusic_core`)** expuesto vía UniFFI (`0.28.3`) para Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`) con navegación InnerTube, búsqueda, radio, resolución de streams, letras multiproveedor, gestión de cola y almacenamiento SQLite.
- **3 estilos visuales en vivo:**
  - *Liquid Glass* (desenfoque en tiempo real con Haze).
  - *Material You Expressive* (píldoras estilo Android 17–18, *Play/Pausa* con *shape morphing*, *split-track sliders* y paleta dinámica de la portada).
  - *Original* (7 temas de fondo y 8 colores de acento).
- **Portada completa estilo Apple Music** con difuminado progresivo continuo hacia afuera, altura y extensión ajustables.
- **9 proveedores de letras** con karaoke palabra por palabra (TTML, Apple Music JSON, NetEase YRC, LRC mejorado), verificador de estado de fuentes y búsqueda manual con vista previa completa.
- **4 subpestañas organizadas en Inicio** (*Para ti*, *Mixes*, *Vídeos*, *Explorar*) con scroll infinito, *pull-to-refresh* y diseño configurable por apartado (*Cuadros* o *Lista de 4*).
- **Predicciones en vivo al escribir** (`throttle-latest`), coincidencias locales instantáneas, recomendaciones compactas y límite configurable de búsquedas recientes.
- **Gestión de cola** con reordenamiento arrastrando el asa (`≡`), acciones configurables al deslizar izquierda/derecha, menú contextual y detalles de la canción.
- **Mini-reproductor persistente** entre reinicios con 1 a 3 botones personalizables.
- **Reproducción y rendimiento:** radio automática (*Autoplay*), caché LRU en disco (150 MB – 2 GB) y precarga en segundo plano (0–5 canciones + letras).
- **Inicio de sesión con Google** mediante WebView y firma `SAPISIDHASH`.
- **Apartado «Acerca de» y actualizador integrado** desde GitHub Releases.

[0.4.0]: https://github.com/como-cuando-que/rust-music/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/como-cuando-que/rust-music/compare/v0.2.1...v0.3.0
[0.2.1]: https://github.com/como-cuando-que/rust-music/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/como-cuando-que/rust-music/compare/v0.1.1...v0.2.0
[0.1.1]: https://github.com/como-cuando-que/rust-music/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/como-cuando-que/rust-music/releases/tag/v0.1.0
