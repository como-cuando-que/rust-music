package com.ytmusic.rust.data

import android.content.Context
import android.content.SharedPreferences
import com.ytmusic.rust.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uniffi.ytmusic_core.LyricsQueryOptions

enum class CoverStyle(val label: String) {
    APPLE_FULL_BLEED("Portada completa"),
    CLASSIC_SQUARE("Cuadrada clásica")
}

enum class UpdateCheckInterval(val label: String, val intervalMs: Long) {
    EVERY_12_HOURS("Cada 12 h", 12L * 60 * 60 * 1000L),
    DAILY("Diario", 24L * 60 * 60 * 1000L),
    WEEKLY("Semanal", 7L * 24 * 60 * 60 * 1000L),
    MONTHLY("Mensual", 30L * 24 * 60 * 60 * 1000L),
    CUSTOM("Personalizado", 0L)
}

enum class AutoDownloadRegenerateInterval(val label: String, val intervalMs: Long) {
    NEVER("Nunca", 0L),
    DAILY("Diaria", 24L * 60 * 60 * 1000),
    WEEKLY("Semanal", 7L * 24 * 60 * 60 * 1000),
    BIWEEKLY("Cada 15 días", 15L * 24 * 60 * 60 * 1000),
    MONTHLY("Mensual", 30L * 24 * 60 * 60 * 1000)
}

val AUTO_DOWNLOAD_PRESET_LIMITS: List<Int> = listOf(50, 75, 100, 150, 200, 300, 500)

enum class VisualStyle(val label: String) {
    LIQUID_GLASS("Liquid Glass"),
    MATERIAL_YOU("Material You"),
    ORIGINAL("Original")
}

enum class PerformanceMode(val label: String) {
    AUTO("Automático"),
    LOW_END("Fluidez (Gama baja)"),
    FULL("Efectos completos")
}

enum class AppBackgroundTheme(
    val label: String,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val surfaceVariantHex: Long,
    val navBarHex: Long,
    val dividerHex: Long
) {
    AMOLED("Negro AMOLED", 0xFF030303, 0xFF121212, 0xFF212121, 0xFF0F0F0F, 0xFF2A2A2A),
    CHARCOAL("Gris Carbón", 0xFF121316, 0xFF1C1E22, 0xFF2A2D34, 0xFF16181C, 0xFF32363E),
    SLATE("Gris Pizarra", 0xFF181B20, 0xFF22262D, 0xFF303640, 0xFF1C2026, 0xFF3A414D),
    MIDNIGHT("Azul Medianoche", 0xFF0B101B, 0xFF141B2B, 0xFF212B42, 0xFF0E1422, 0xFF2A3650),
    PURPLE("Púrpura Nocturno", 0xFF110B1A, 0xFF1C1329, 0xFF2A1E3D, 0xFF150E20, 0xFF35264B),
    FOREST("Verde Bosque", 0xFF0A1410, 0xFF13221C, 0xFF1F332B, 0xFF0E1A15, 0xFF294137),
    BURGUNDY("Borgoña Oscuro", 0xFF160B0E, 0xFF241318, 0xFF351D24, 0xFF1B0E12, 0xFF42252E)
}

enum class AppAccentColor(val label: String, val colorHex: Long) {
    RUST_RED("Rojo Rust", 0xFFFF0033),
    CORAL("Naranja Coral", 0xFFFF5722),
    BLUE("Azul Eléctrico", 0xFF2979FF),
    CYAN("Cian", 0xFF00D4E6),
    EMERALD("Esmeralda", 0xFF00D66F),
    VIOLET("Violeta", 0xFF9C4DFF),
    PINK("Rosa", 0xFFFF2E93),
    AMBER("Ámbar", 0xFFFFB300)
}

enum class HomeShelfStyle(val label: String) {
    GRID_CARDS("Cuadros"),
    LIST_4_ROWS("Lista de 4")
}

enum class HomeShelfCategory(
    val key: String,
    val label: String,
    val description: String,
    val defaultStyle: HomeShelfStyle
) {
    QUICK_PICKS(
        key = "cat_quick_picks",
        label = "Selección rápida y sugerencias",
        description = "Me gusta y sugerencias, Selección rápida, Mezcla sin conexión",
        defaultStyle = HomeShelfStyle.LIST_4_ROWS
    ),
    LISTEN_AGAIN(
        key = "cat_listen_again",
        label = "Volver a escuchar y favoritos",
        description = "Volver a escuchar, Favoritos olvidados, Tus favoritas descargadas",
        defaultStyle = HomeShelfStyle.GRID_CARDS
    ),
    MIXES(
        key = "cat_mixes",
        label = "Mixes, radios y playlists",
        description = "Mixes para ti, Covers, Clásicos, Estados de ánimo, Mixes por artista",
        defaultStyle = HomeShelfStyle.GRID_CARDS
    ),
    VIDEOS(
        key = "cat_videos",
        label = "Vídeos musicales",
        description = "Vídeos para ti, Actuaciones en vivo",
        defaultStyle = HomeShelfStyle.GRID_CARDS
    ),
    ALBUMS_EXPLORE(
        key = "cat_albums_explore",
        label = "Álbumes, tendencias y lanzamientos",
        description = "Álbumes nuevos, Tendencias, Explorar, Recién descargadas",
        defaultStyle = HomeShelfStyle.GRID_CARDS
    )
}

fun classifyHomeShelfCategory(
    title: String,
    isList: Boolean,
    isVideo: Boolean = false
): HomeShelfCategory {
    val l = title.trim().lowercase()
    return when {
        isVideo || l.contains("vídeo") || l.contains("video") || l.contains("en vivo") ||
            l.contains("live") || l.contains("actuacion") || l.contains("presentacion") ->
            HomeShelfCategory.VIDEOS
        l.contains("volver a escuchar") || l.contains("listen again") ||
            l.contains("favoritos") || l.contains("forgotten") || l.contains("favoritas descargadas") ->
            HomeShelfCategory.LISTEN_AGAIN
        l.contains("me gusta y sugerencias") || l.contains("selección rápida") ||
            l.contains("seleccion rapida") || l.contains("quick picks") ||
            l.contains("mezcla sin conexión") || l.contains("mezcla sin conexion") ->
            HomeShelfCategory.QUICK_PICKS
        l.contains("tendencia") || l.contains("lanzamiento") || l.contains("álbum") ||
            l.contains("album") || l.contains("nuevo") || l.contains("explorar") ||
            l.contains("chart") || l.contains("recién descargad") || l.contains("recien descargad") ->
            HomeShelfCategory.ALBUMS_EXPLORE
        l.contains("mix") || l.contains("radio") || l.contains("cover") ||
            l.contains("remix") || l.contains("clásico") || l.contains("clasico") ||
            l.contains("playlist") || l.contains("lista") || l.contains("ánimo") ||
            l.contains("animo") || l.contains("mood") || l.contains("esencial") ->
            HomeShelfCategory.MIXES
        isList -> HomeShelfCategory.QUICK_PICKS
        else -> HomeShelfCategory.MIXES
    }
}

val DEFAULT_KNOWN_HOME_SHELVES: List<String> = listOf(
    "Volver a escuchar",
    "Favoritos olvidados",
    "Me gusta y sugerencias",
    "Mixes de canciones",
    "Covers y remixes",
    "Videos musicales para ti",
    "Clásicos inolvidables",
    "Tendencias",
    "Álbumes y singles nuevos"
)

enum class MiniPlayerButton(val label: String) {
    PREVIOUS("Anterior"),
    LIKE("Me gusta"),
    PLAY_PAUSE("Play / Pausa"),
    NEXT("Siguiente"),
    LYRICS("Letra"),
    QUEUE("Cola")
}

enum class QueueSwipeAction(val label: String) {
    REMOVE("Quitar de la cola"),
    PLAY_NEXT("Reproducir a continuación"),
    TOGGLE_LIKE("Me gusta"),
    NONE("Desactivado")
}

val DEFAULT_MINI_PLAYER_BUTTONS: List<MiniPlayerButton> = listOf(
    MiniPlayerButton.PLAY_PAUSE,
    MiniPlayerButton.NEXT
)

val CACHE_SIZE_OPTIONS_MB: List<Int> = listOf(150, 300, 500, 1024, 2048)

fun formatCacheSizeMb(mb: Int): String = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"

enum class LyricsFontSize(val label: String, val normalSp: Float, val activeSp: Float, val lineHeightSp: Float) {
    SMALL("Pequeña", 16f, 20f, 25f),
    MEDIUM("Normal", 19f, 24f, 30f),
    LARGE("Grande", 22f, 28f, 35f)
}

data class LyricsProviderMeta(
    val id: String,
    val displayName: String,
    val description: String,
    val requiresConfig: Boolean = false
)

val ALL_LYRICS_PROVIDERS: List<LyricsProviderMeta> = listOf(
    LyricsProviderMeta(
        id = "paxsenix_apple",
        displayName = "PaxSenix • Apple Music",
        description = "Sílabas sincronizadas tipo karaoke (público)"
    ),
    LyricsProviderMeta(
        id = "lrcred",
        displayName = "LRC.red • BetterLyrics",
        description = "TTML/LRC mediante ISRC de Deezer (público)"
    ),
    LyricsProviderMeta(
        id = "lrclib",
        displayName = "LRCLIB",
        description = "Letras sincronizadas y planas (público)"
    ),
    LyricsProviderMeta(
        id = "kugou",
        displayName = "KuGou Music",
        description = "Catálogo internacional y asiático (público)"
    ),
    LyricsProviderMeta(
        id = "netease",
        displayName = "NetEase 163",
        description = "Karaoke YRC palabra por palabra o LRC (público)"
    ),
    LyricsProviderMeta(
        id = "ytmusic",
        displayName = "YouTube Music",
        description = "Letra oficial sin sincronizar (público)"
    ),
    LyricsProviderMeta(
        id = "betterlyrics_api",
        displayName = "BetterLyrics API",
        description = "Requiere URL propia o clave X-API-Key",
        requiresConfig = true
    ),
    LyricsProviderMeta(
        id = "simpmusic",
        displayName = "SimpMusic",
        description = "Requiere URL de instancia auto-hospedada",
        requiresConfig = true
    ),
    LyricsProviderMeta(
        id = "paxsenix_ext",
        displayName = "PaxSenix • Spotify / Musixmatch",
        description = "Requiere API key Bearer de PaxSenix",
        requiresConfig = true
    )
)

val DEFAULT_PROVIDER_ORDER: List<String> = ALL_LYRICS_PROVIDERS.map { it.id }
val DEFAULT_ENABLED_PROVIDERS: Set<String> = ALL_LYRICS_PROVIDERS
    .filterNot { it.requiresConfig }
    .map { it.id }
    .toSet()

data class PlayerSettings(
    val visualStyle: VisualStyle = VisualStyle.ORIGINAL,
    val materialYouGlobal: Boolean = true,
    val liquidGlassCoverAccent: Boolean = false,
    val backgroundTheme: AppBackgroundTheme = AppBackgroundTheme.AMOLED,
    val accentColor: AppAccentColor = AppAccentColor.RUST_RED,
    val backdropBlurPercent: Float = 75f,
    val liquidGlassBlurDp: Float = 18f,
    val liquidGlassTransparency: Float = 0.65f,
    val coverStyle: CoverStyle = CoverStyle.APPLE_FULL_BLEED,
    val coverHeightFraction: Float = 0.57f,
    val coverFadeIntensity: Float = 0.30f,
    val miniPlayerButtons: List<MiniPlayerButton> = DEFAULT_MINI_PLAYER_BUTTONS,
    val showVolumeSlider: Boolean = true,
    val showQualityBadge: Boolean = true,
    val dynamicSearchPlaceholder: Boolean = true,
    val recentSearchesLimit: Int = 5,
    val tabTransitionMs: Int = 220,
    val performanceMode: PerformanceMode = PerformanceMode.AUTO,
    val autoplayEnabled: Boolean = true,
    val preferStudioAudio: Boolean = true,
    val gaplessPlaybackEnabled: Boolean = true,
    val queueSwipeLeftAction: QueueSwipeAction = QueueSwipeAction.REMOVE,
    val queueSwipeRightAction: QueueSwipeAction = QueueSwipeAction.PLAY_NEXT,
    val homeShelfStyles: Map<String, HomeShelfStyle> = emptyMap(),
    val knownHomeShelves: List<String> = DEFAULT_KNOWN_HOME_SHELVES,
    val preloadCount: Int = 2,
    val preloadLyrics: Boolean = true,
    val maxCacheMb: Int = 150,
    val wordByWordKaraoke: Boolean = true,
    val lyricsFontSize: LyricsFontSize = LyricsFontSize.MEDIUM,
    val preferredLyricsProvider: String? = null,
    val providerOrder: List<String> = DEFAULT_PROVIDER_ORDER,
    val enabledProviders: Set<String> = DEFAULT_ENABLED_PROVIDERS,
    val paxsenixApiKey: String = "",
    val betterLyricsApiUrl: String = "",
    val betterLyricsApiKey: String = "",
    val simpMusicApiUrl: String = "",
    val lastUpdateCheckMs: Long = 0L,
    val updateSnoozedUntilMs: Long = 0L,
    val updateSnoozedTag: String = "",
    val updateLatestEtag: String = "",
    val updateCheckInterval: UpdateCheckInterval = UpdateCheckInterval.EVERY_12_HOURS,
    val updateCheckCustomHours: Int = 48,
    val cachedLatestReleaseJson: String = "",
    val downloadsEnabled: Boolean = true,
    val autoDownloadEnabled: Boolean = false,
    val autoDownloadLimit: Int = 50,
    val autoDownloadIncludeRecommendations: Boolean = false,
    val downloadWifiOnly: Boolean = true,
    val autoDownloadRegenerateInterval: AutoDownloadRegenerateInterval = AutoDownloadRegenerateInterval.NEVER,
    val autoDownloadRegenKeepManual: Boolean = true,
    val lastAutoDownloadRegenMs: Long = 0L,
    val animatedCoversEnabled: Boolean = true,
    val animatedCoversWifiOnly: Boolean = false,
    val lastSeenAppVersion: String = ""
) {
    val liquidGlassEnabled: Boolean
        get() = visualStyle == VisualStyle.LIQUID_GLASS

    val effectiveUpdateCheckIntervalMs: Long
        get() = if (updateCheckInterval == UpdateCheckInterval.CUSTOM) {
            updateCheckCustomHours.coerceIn(12, 720) * 3_600_000L
        } else {
            updateCheckInterval.intervalMs
        }

    fun updateCheckIntervalDescription(): String = when (updateCheckInterval) {
        UpdateCheckInterval.EVERY_12_HOURS -> "cada 12 horas"
        UpdateCheckInterval.DAILY -> "todos los días"
        UpdateCheckInterval.WEEKLY -> "cada semana"
        UpdateCheckInterval.MONTHLY -> "cada mes"
        UpdateCheckInterval.CUSTOM -> {
            val h = updateCheckCustomHours.coerceIn(12, 720)
            if (h >= 24 && h % 24 == 0) {
                val d = h / 24
                if (d == 1) "cada 1 día" else "cada $d días"
            } else {
                "cada $h horas"
            }
        }
    }

    fun customIntervalShortLabel(): String {
        val h = updateCheckCustomHours.coerceIn(12, 720)
        return if (h >= 24 && h % 24 == 0) "${h / 24} d" else "$h h"
    }

    fun toLyricsQueryOptions(overrideProvider: String? = null): LyricsQueryOptions {
        val forced = overrideProvider ?: preferredLyricsProvider
        val providers = if (!forced.isNullOrBlank()) {
            listOf(forced)
        } else {
            val active = providerOrder.filter { it in enabledProviders }
            active.ifEmpty { DEFAULT_ENABLED_PROVIDERS.toList() }
        }
        return LyricsQueryOptions(
            enabledProviders = providers,
            paxsenixApiKey = paxsenixApiKey.trim().ifEmpty { null },
            betterlyricsApiUrl = betterLyricsApiUrl.trim().ifEmpty { null },
            betterlyricsApiKey = betterLyricsApiKey.trim().ifEmpty { null },
            simpmusicApiUrl = simpMusicApiUrl.trim().ifEmpty { null }
        )
    }
}

object AppSettingsStore {
    private const val PREFS_NAME = "ytmusic_settings"

    private const val KEY_LIQUID_GLASS = "liquid_glass_enabled"
    private const val KEY_VISUAL_STYLE = "visual_style"
    private const val KEY_MATERIAL_YOU_GLOBAL = "material_you_global"
    private const val KEY_GLASS_COVER_ACCENT = "liquid_glass_cover_accent"
    private const val KEY_BG_THEME = "app_background_theme"
    private const val KEY_ACCENT_COLOR = "app_accent_color"
    private const val KEY_HOME_SHELF_STYLES = "home_shelf_styles"
    private const val KEY_KNOWN_HOME_SHELVES = "known_home_shelves"
    private const val KEY_BACKDROP_BLUR = "backdrop_blur_percent"
    private const val KEY_BLUR_DP = "liquid_glass_blur_v3_dp"
    private const val KEY_GLASS_TRANSPARENCY = "liquid_glass_transparency"
    private const val KEY_COVER_STYLE = "cover_style"
    private const val KEY_COVER_HEIGHT = "cover_height_fraction"
    private const val KEY_COVER_FADE = "cover_fade_intensity_v2"
    private const val KEY_MINI_BUTTONS = "mini_player_buttons"
    private const val KEY_SHOW_VOLUME = "show_volume_slider"
    private const val KEY_SHOW_QUALITY = "show_quality_badge"
    private const val KEY_DYNAMIC_PLACEHOLDER = "dynamic_search_placeholder"
    private const val KEY_RECENT_SEARCHES_LIMIT = "recent_searches_limit"
    private const val KEY_TAB_TRANSITION_MS = "tab_transition_ms"
    private const val KEY_AUTOPLAY = "autoplay_enabled"
    private const val KEY_QUEUE_SWIPE_LEFT = "queue_swipe_left"
    private const val KEY_QUEUE_SWIPE_RIGHT = "queue_swipe_right"
    private const val KEY_PRELOAD_COUNT = "preload_count"
    private const val KEY_PRELOAD_LYRICS = "preload_lyrics"
    private const val KEY_MAX_CACHE_MB = "max_cache_mb"
    private const val KEY_WORD_KARAOKE = "word_by_word_karaoke"
    private const val KEY_LYRICS_FONT = "lyrics_font_size"
    private const val KEY_PREFERRED_PROVIDER = "preferred_lyrics_provider"
    private const val KEY_PROVIDER_ORDER = "provider_order"
    private const val KEY_ENABLED_PROVIDERS = "enabled_providers"
    private const val KEY_PAXSENIX_KEY = "paxsenix_api_key"
    private const val KEY_BL_URL = "betterlyrics_api_url"
    private const val KEY_BL_KEY = "betterlyrics_api_key"
    private const val KEY_SM_URL = "simpmusic_api_url"
    private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
    private const val KEY_UPDATE_SNOOZED_UNTIL_MS = "update_snoozed_until_ms"
    private const val KEY_UPDATE_SNOOZED_TAG = "update_snoozed_tag"
    private const val KEY_UPDATE_LATEST_ETAG = "update_latest_etag"
    private const val KEY_UPDATE_CHECK_INTERVAL = "update_check_interval"
    private const val KEY_UPDATE_CHECK_CUSTOM_HOURS = "update_check_custom_hours"
    private const val KEY_CACHED_LATEST_RELEASE_JSON = "cached_latest_release_json"
    private const val KEY_DOWNLOADS_ENABLED = "downloads_enabled"
    private const val KEY_AUTO_DOWNLOAD_ENABLED = "auto_download_enabled"
    private const val KEY_AUTO_DOWNLOAD_LIMIT = "auto_download_limit"
    private const val KEY_AUTO_DL_INCLUDE_RECS = "auto_download_include_recommendations"
    private const val KEY_DOWNLOAD_WIFI_ONLY = "download_wifi_only"
    private const val KEY_AUTO_DL_REGEN_INTERVAL = "auto_download_regen_interval"
    private const val KEY_AUTO_DL_REGEN_KEEP_MANUAL = "auto_download_regen_keep_manual"
    private const val KEY_LAST_AUTO_DL_REGEN_MS = "last_auto_download_regen_ms"
    private const val KEY_ANIMATED_COVERS_ENABLED = "animated_covers_enabled"
    private const val KEY_ANIMATED_COVERS_WIFI_ONLY = "animated_covers_wifi_only"
    private const val KEY_PERFORMANCE_MODE = "performance_mode"
    private const val KEY_PREFER_STUDIO_AUDIO = "prefer_studio_audio"
    private const val KEY_GAPLESS_PLAYBACK = "gapless_playback_enabled"
    private const val KEY_LAST_SEEN_APP_VERSION = "last_seen_app_version"

    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(PlayerSettings())
    val state: StateFlow<PlayerSettings> = _state.asStateFlow()

    val current: PlayerSettings
        get() = _state.value

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        if (sp.all.isEmpty()) {
            // Fresh install: mark current version as seen so we don't show the post-update dialog
            sp.edit().putString(KEY_LAST_SEEN_APP_VERSION, BuildConfig.VERSION_NAME).apply()
        }
        _state.value = load(sp)
    }

    private fun load(sp: SharedPreferences): PlayerSettings {
        val knownIds = DEFAULT_PROVIDER_ORDER.toSet()
        val savedOrder = sp.getString(KEY_PROVIDER_ORDER, null)
            ?.split(",")
            ?.filter { it in knownIds }
            ?.distinct()
            .orEmpty()
        val mergedOrder = (savedOrder + DEFAULT_PROVIDER_ORDER.filterNot { it in savedOrder })

        val savedEnabled = sp.getStringSet(KEY_ENABLED_PROVIDERS, null)
            ?.filter { it in knownIds }
            ?.toSet()
            ?: DEFAULT_ENABLED_PROVIDERS

        val coverStyle = sp.getString(KEY_COVER_STYLE, null)
            ?.let { name -> CoverStyle.entries.firstOrNull { it.name == name } }
            ?: CoverStyle.APPLE_FULL_BLEED

        val miniButtons = sp.getString(KEY_MINI_BUTTONS, null)
            ?.split(",")
            ?.mapNotNull { name -> MiniPlayerButton.entries.firstOrNull { it.name == name } }
            ?.distinct()
            ?.take(3)
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_MINI_PLAYER_BUTTONS

        val fontSize = sp.getString(KEY_LYRICS_FONT, null)
            ?.let { name -> LyricsFontSize.entries.firstOrNull { it.name == name } }
            ?: LyricsFontSize.MEDIUM

        val swipeLeft = sp.getString(KEY_QUEUE_SWIPE_LEFT, null)
            ?.let { name -> QueueSwipeAction.entries.firstOrNull { it.name == name } }
            ?: QueueSwipeAction.REMOVE

        val swipeRight = sp.getString(KEY_QUEUE_SWIPE_RIGHT, null)
            ?.let { name -> QueueSwipeAction.entries.firstOrNull { it.name == name } }
            ?: QueueSwipeAction.PLAY_NEXT

        val visualStyle = sp.getString(KEY_VISUAL_STYLE, null)
            ?.let { name -> VisualStyle.entries.firstOrNull { it.name == name } }
            ?: if (sp.contains(KEY_LIQUID_GLASS)) {
                if (sp.getBoolean(KEY_LIQUID_GLASS, false)) VisualStyle.LIQUID_GLASS else VisualStyle.ORIGINAL
            } else {
                VisualStyle.ORIGINAL
            }

        val performanceMode = sp.getString(KEY_PERFORMANCE_MODE, null)
            ?.let { name -> PerformanceMode.entries.firstOrNull { it.name == name } }
            ?: PerformanceMode.AUTO

        val bgTheme = sp.getString(KEY_BG_THEME, null)
            ?.let { name -> AppBackgroundTheme.entries.firstOrNull { it.name == name } }
            ?: AppBackgroundTheme.AMOLED

        val accentColor = sp.getString(KEY_ACCENT_COLOR, null)
            ?.let { name -> AppAccentColor.entries.firstOrNull { it.name == name } }
            ?: AppAccentColor.RUST_RED

        val autoDlRegenInterval = sp.getString(KEY_AUTO_DL_REGEN_INTERVAL, null)
            ?.let { name -> AutoDownloadRegenerateInterval.entries.firstOrNull { it.name == name } }
            ?: AutoDownloadRegenerateInterval.NEVER

        val updateCheckInterval = sp.getString(KEY_UPDATE_CHECK_INTERVAL, null)
            ?.let { name -> UpdateCheckInterval.entries.firstOrNull { it.name == name } }
            ?: UpdateCheckInterval.EVERY_12_HOURS

        val shelfStylesMap = mutableMapOf<String, HomeShelfStyle>()
        sp.getString(KEY_HOME_SHELF_STYLES, null)
            ?.split("\n")
            ?.forEach { line ->
                val idx = line.indexOf('=')
                if (idx > 0) {
                    val k = line.substring(0, idx)
                    val v = line.substring(idx + 1)
                    HomeShelfStyle.entries.firstOrNull { it.name == v }?.let { shelfStylesMap[k] = it }
                }
            }

        val savedKnownShelves = sp.getString(KEY_KNOWN_HOME_SHELVES, null)
            ?.split("\n")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val mergedKnown = LinkedHashMap<String, String>()
        for (t in DEFAULT_KNOWN_HOME_SHELVES) mergedKnown[normalizeShelfKey(t)] = t
        for (t in savedKnownShelves) mergedKnown.putIfAbsent(normalizeShelfKey(t), t)

        return PlayerSettings(
            visualStyle = visualStyle,
            materialYouGlobal = sp.getBoolean(KEY_MATERIAL_YOU_GLOBAL, true),
            liquidGlassCoverAccent = sp.getBoolean(KEY_GLASS_COVER_ACCENT, false),
            backgroundTheme = bgTheme,
            accentColor = accentColor,
            backdropBlurPercent = sp.getFloat(KEY_BACKDROP_BLUR, 75f).coerceIn(0f, 100f),
            liquidGlassBlurDp = sp.getFloat(KEY_BLUR_DP, 18f).coerceIn(0f, 32f),
            liquidGlassTransparency = sp.getFloat(KEY_GLASS_TRANSPARENCY, 0.65f).coerceIn(0.10f, 0.95f),
            coverStyle = coverStyle,
            coverHeightFraction = sp.getFloat(KEY_COVER_HEIGHT, 0.57f).coerceIn(0.45f, 0.68f),
            coverFadeIntensity = sp.getFloat(KEY_COVER_FADE, 0.30f).coerceIn(0f, 1f),
            miniPlayerButtons = miniButtons,
            showVolumeSlider = sp.getBoolean(KEY_SHOW_VOLUME, true),
            showQualityBadge = sp.getBoolean(KEY_SHOW_QUALITY, true),
            dynamicSearchPlaceholder = sp.getBoolean(KEY_DYNAMIC_PLACEHOLDER, true),
            recentSearchesLimit = sp.getInt(KEY_RECENT_SEARCHES_LIMIT, 5).coerceIn(2, 15),
            tabTransitionMs = sp.getInt(KEY_TAB_TRANSITION_MS, 220).coerceIn(0, 600),
            performanceMode = performanceMode,
            autoplayEnabled = sp.getBoolean(KEY_AUTOPLAY, true),
            preferStudioAudio = sp.getBoolean(KEY_PREFER_STUDIO_AUDIO, true),
            gaplessPlaybackEnabled = sp.getBoolean(KEY_GAPLESS_PLAYBACK, true),
            queueSwipeLeftAction = swipeLeft,
            queueSwipeRightAction = swipeRight,
            homeShelfStyles = shelfStylesMap,
            knownHomeShelves = mergedKnown.values.toList(),
            preloadCount = sp.getInt(KEY_PRELOAD_COUNT, 2).coerceIn(0, 5),
            preloadLyrics = sp.getBoolean(KEY_PRELOAD_LYRICS, true),
            maxCacheMb = sp.getInt(KEY_MAX_CACHE_MB, 150).coerceIn(150, 2048),
            wordByWordKaraoke = sp.getBoolean(KEY_WORD_KARAOKE, true),
            lyricsFontSize = fontSize,
            preferredLyricsProvider = sp.getString(KEY_PREFERRED_PROVIDER, null)?.takeIf { it.isNotBlank() },
            providerOrder = mergedOrder,
            enabledProviders = savedEnabled,
            paxsenixApiKey = sp.getString(KEY_PAXSENIX_KEY, "") ?: "",
            betterLyricsApiUrl = sp.getString(KEY_BL_URL, "") ?: "",
            betterLyricsApiKey = sp.getString(KEY_BL_KEY, "") ?: "",
            simpMusicApiUrl = sp.getString(KEY_SM_URL, "") ?: "",
            lastUpdateCheckMs = sp.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L),
            updateSnoozedUntilMs = sp.getLong(KEY_UPDATE_SNOOZED_UNTIL_MS, 0L),
            updateSnoozedTag = sp.getString(KEY_UPDATE_SNOOZED_TAG, "") ?: "",
            updateLatestEtag = sp.getString(KEY_UPDATE_LATEST_ETAG, "") ?: "",
            updateCheckInterval = updateCheckInterval,
            updateCheckCustomHours = sp.getInt(KEY_UPDATE_CHECK_CUSTOM_HOURS, 48).coerceIn(12, 720),
            cachedLatestReleaseJson = sp.getString(KEY_CACHED_LATEST_RELEASE_JSON, "") ?: "",
            downloadsEnabled = sp.getBoolean(KEY_DOWNLOADS_ENABLED, true),
            autoDownloadEnabled = sp.getBoolean(KEY_AUTO_DOWNLOAD_ENABLED, false),
            autoDownloadLimit = sp.getInt(KEY_AUTO_DOWNLOAD_LIMIT, 50).coerceAtLeast(50),
            autoDownloadIncludeRecommendations = sp.getBoolean(KEY_AUTO_DL_INCLUDE_RECS, false),
            downloadWifiOnly = sp.getBoolean(KEY_DOWNLOAD_WIFI_ONLY, true),
            autoDownloadRegenerateInterval = autoDlRegenInterval,
            autoDownloadRegenKeepManual = sp.getBoolean(KEY_AUTO_DL_REGEN_KEEP_MANUAL, true),
            lastAutoDownloadRegenMs = sp.getLong(KEY_LAST_AUTO_DL_REGEN_MS, 0L),
            animatedCoversEnabled = sp.getBoolean(KEY_ANIMATED_COVERS_ENABLED, true),
            animatedCoversWifiOnly = sp.getBoolean(KEY_ANIMATED_COVERS_WIFI_ONLY, false),
            lastSeenAppVersion = sp.getString(KEY_LAST_SEEN_APP_VERSION, "") ?: ""
        )
    }

    fun update(transform: (PlayerSettings) -> PlayerSettings) {
        val next = transform(_state.value)
        _state.update { next }
        prefs?.edit()?.apply {
            putBoolean(KEY_LIQUID_GLASS, next.liquidGlassEnabled)
            putString(KEY_VISUAL_STYLE, next.visualStyle.name)
            putBoolean(KEY_MATERIAL_YOU_GLOBAL, next.materialYouGlobal)
            putBoolean(KEY_GLASS_COVER_ACCENT, next.liquidGlassCoverAccent)
            putString(KEY_BG_THEME, next.backgroundTheme.name)
            putString(KEY_ACCENT_COLOR, next.accentColor.name)
            putString(KEY_HOME_SHELF_STYLES, next.homeShelfStyles.entries.joinToString("\n") { "${it.key}=${it.value.name}" })
            putString(KEY_KNOWN_HOME_SHELVES, next.knownHomeShelves.joinToString("\n"))
            putFloat(KEY_BACKDROP_BLUR, next.backdropBlurPercent)
            putFloat(KEY_BLUR_DP, next.liquidGlassBlurDp)
            putFloat(KEY_GLASS_TRANSPARENCY, next.liquidGlassTransparency)
            putString(KEY_COVER_STYLE, next.coverStyle.name)
            putFloat(KEY_COVER_HEIGHT, next.coverHeightFraction)
            putFloat(KEY_COVER_FADE, next.coverFadeIntensity)
            putString(KEY_MINI_BUTTONS, next.miniPlayerButtons.joinToString(",") { it.name })
            putBoolean(KEY_SHOW_VOLUME, next.showVolumeSlider)
            putBoolean(KEY_SHOW_QUALITY, next.showQualityBadge)
            putBoolean(KEY_DYNAMIC_PLACEHOLDER, next.dynamicSearchPlaceholder)
            putInt(KEY_RECENT_SEARCHES_LIMIT, next.recentSearchesLimit)
            putInt(KEY_TAB_TRANSITION_MS, next.tabTransitionMs)
            putString(KEY_PERFORMANCE_MODE, next.performanceMode.name)
            putBoolean(KEY_AUTOPLAY, next.autoplayEnabled)
            putBoolean(KEY_PREFER_STUDIO_AUDIO, next.preferStudioAudio)
            putBoolean(KEY_GAPLESS_PLAYBACK, next.gaplessPlaybackEnabled)
            putString(KEY_QUEUE_SWIPE_LEFT, next.queueSwipeLeftAction.name)
            putString(KEY_QUEUE_SWIPE_RIGHT, next.queueSwipeRightAction.name)
            putInt(KEY_PRELOAD_COUNT, next.preloadCount)
            putBoolean(KEY_PRELOAD_LYRICS, next.preloadLyrics)
            putInt(KEY_MAX_CACHE_MB, next.maxCacheMb)
            putBoolean(KEY_WORD_KARAOKE, next.wordByWordKaraoke)
            putString(KEY_LYRICS_FONT, next.lyricsFontSize.name)
            putString(KEY_PREFERRED_PROVIDER, next.preferredLyricsProvider ?: "")
            putString(KEY_PROVIDER_ORDER, next.providerOrder.joinToString(","))
            putStringSet(KEY_ENABLED_PROVIDERS, next.enabledProviders)
            putString(KEY_PAXSENIX_KEY, next.paxsenixApiKey)
            putString(KEY_BL_URL, next.betterLyricsApiUrl)
            putString(KEY_BL_KEY, next.betterLyricsApiKey)
            putString(KEY_SM_URL, next.simpMusicApiUrl)
            putLong(KEY_LAST_UPDATE_CHECK_MS, next.lastUpdateCheckMs)
            putLong(KEY_UPDATE_SNOOZED_UNTIL_MS, next.updateSnoozedUntilMs)
            putString(KEY_UPDATE_SNOOZED_TAG, next.updateSnoozedTag)
            putString(KEY_UPDATE_LATEST_ETAG, next.updateLatestEtag)
            putString(KEY_UPDATE_CHECK_INTERVAL, next.updateCheckInterval.name)
            putInt(KEY_UPDATE_CHECK_CUSTOM_HOURS, next.updateCheckCustomHours.coerceIn(12, 720))
            putString(KEY_CACHED_LATEST_RELEASE_JSON, next.cachedLatestReleaseJson)
            putBoolean(KEY_DOWNLOADS_ENABLED, next.downloadsEnabled)
            putBoolean(KEY_AUTO_DOWNLOAD_ENABLED, next.autoDownloadEnabled)
            putInt(KEY_AUTO_DOWNLOAD_LIMIT, next.autoDownloadLimit.coerceAtLeast(50))
            putBoolean(KEY_AUTO_DL_INCLUDE_RECS, next.autoDownloadIncludeRecommendations)
            putBoolean(KEY_DOWNLOAD_WIFI_ONLY, next.downloadWifiOnly)
            putString(KEY_AUTO_DL_REGEN_INTERVAL, next.autoDownloadRegenerateInterval.name)
            putBoolean(KEY_AUTO_DL_REGEN_KEEP_MANUAL, next.autoDownloadRegenKeepManual)
            putLong(KEY_LAST_AUTO_DL_REGEN_MS, next.lastAutoDownloadRegenMs)
            putBoolean(KEY_ANIMATED_COVERS_ENABLED, next.animatedCoversEnabled)
            putBoolean(KEY_ANIMATED_COVERS_WIFI_ONLY, next.animatedCoversWifiOnly)
            putString(KEY_LAST_SEEN_APP_VERSION, next.lastSeenAppVersion)
            apply()
        }
    }

    fun toggleProvider(id: String, enabled: Boolean) {
        update { s ->
            val set = s.enabledProviders.toMutableSet()
            if (enabled) set.add(id) else set.remove(id)
            s.copy(enabledProviders = set)
        }
    }

    fun moveProvider(id: String, delta: Int) {
        update { s ->
            val list = s.providerOrder.toMutableList()
            val idx = list.indexOf(id)
            if (idx == -1) return@update s
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (target == idx) return@update s
            val item = list.removeAt(idx)
            list.add(target, item)
            s.copy(providerOrder = list)
        }
    }

    fun addMiniPlayerButton(button: MiniPlayerButton): String? {
        val cur = _state.value.miniPlayerButtons
        if (button in cur) return null
        if (cur.size >= 3) {
            return "Máximo 3 botones. Quita uno primero."
        }
        update { s -> s.copy(miniPlayerButtons = s.miniPlayerButtons + button) }
        return null
    }

    fun removeMiniPlayerButton(button: MiniPlayerButton): String? {
        val cur = _state.value.miniPlayerButtons
        if (button !in cur) return null
        if (cur.size <= 1) {
            return "Debe haber al menos 1 botón"
        }
        update { s -> s.copy(miniPlayerButtons = s.miniPlayerButtons.filterNot { it == button }) }
        return null
    }

    fun moveMiniPlayerButton(button: MiniPlayerButton, delta: Int) {
        update { s ->
            val list = s.miniPlayerButtons.toMutableList()
            val idx = list.indexOf(button)
            if (idx == -1) return@update s
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (target == idx) return@update s
            val item = list.removeAt(idx)
            list.add(target, item)
            s.copy(miniPlayerButtons = list)
        }
    }

    fun normalizeShelfKey(title: String): String = title.trim().lowercase()

    fun resolveHomeShelfStyle(title: String, defaultIsList: Boolean): HomeShelfStyle {
        val cat = classifyHomeShelfCategory(title, defaultIsList)
        return resolveHomeCategoryStyle(cat)
    }

    fun resolveHomeCategoryStyle(category: HomeShelfCategory): HomeShelfStyle {
        return _state.value.homeShelfStyles[category.key] ?: category.defaultStyle
    }

    fun setHomeCategoryStyle(category: HomeShelfCategory, style: HomeShelfStyle) {
        update { s ->
            val updated = s.homeShelfStyles.toMutableMap()
            updated[category.key] = style
            s.copy(homeShelfStyles = updated)
        }
    }

    fun setHomeShelfStyle(title: String, style: HomeShelfStyle) {
        val key = normalizeShelfKey(title)
        if (key.isEmpty()) return
        update { s ->
            val updated = s.homeShelfStyles.toMutableMap()
            updated[key] = style
            s.copy(homeShelfStyles = updated)
        }
    }

    fun resetHomeShelfStyles() {
        update { s -> s.copy(homeShelfStyles = emptyMap()) }
    }

    fun registerKnownHomeShelves(titles: List<String>) {
        if (titles.isEmpty()) return
        val cur = _state.value.knownHomeShelves
        val existingKeys = cur.mapTo(HashSet()) { normalizeShelfKey(it) }
        val toAdd = mutableListOf<String>()
        for (raw in titles) {
            val clean = raw.trim()
            if (clean.isEmpty()) continue
            val k = normalizeShelfKey(clean)
            if (existingKeys.add(k)) {
                toAdd.add(clean)
            }
        }
        if (toAdd.isNotEmpty()) {
            update { s -> s.copy(knownHomeShelves = s.knownHomeShelves + toAdd) }
        }
    }
}
