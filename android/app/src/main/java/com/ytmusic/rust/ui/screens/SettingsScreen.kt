package com.ytmusic.rust.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ytmusic.rust.BuildConfig
import com.ytmusic.rust.R
import com.ytmusic.rust.data.ALL_LYRICS_PROVIDERS
import com.ytmusic.rust.data.AppAccentColor
import com.ytmusic.rust.data.AppBackgroundTheme
import com.ytmusic.rust.data.AppScreenCache
import com.ytmusic.rust.data.AppSettingsStore
import com.ytmusic.rust.data.AUTO_DOWNLOAD_PRESET_LIMITS
import com.ytmusic.rust.data.AppUpdater
import com.ytmusic.rust.data.AutoDownloadRegenerateInterval
import com.ytmusic.rust.data.CACHE_SIZE_OPTIONS_MB
import com.ytmusic.rust.data.CoverStyle
import com.ytmusic.rust.data.HomeShelfCategory
import com.ytmusic.rust.data.HomeShelfStyle
import com.ytmusic.rust.data.LyricsFontSize
import com.ytmusic.rust.data.MiniPlayerButton
import com.ytmusic.rust.data.NetworkMonitor
import com.ytmusic.rust.data.PerformanceMode
import com.ytmusic.rust.data.PlayerSettings
import com.ytmusic.rust.data.QueueSwipeAction
import com.ytmusic.rust.data.ReleaseNoteBlock
import com.ytmusic.rust.data.UpdateCheckInterval
import com.ytmusic.rust.data.UpdateCheckResult
import com.ytmusic.rust.data.VisualStyle
import com.ytmusic.rust.data.formatCacheSizeMb
import com.ytmusic.rust.playback.AudioCacheManager
import com.ytmusic.rust.playback.TrackDownloadManager
import com.ytmusic.rust.ui.components.AdaptiveFilterChip
import com.ytmusic.rust.ui.components.AdaptiveInTreeDialog
import com.ytmusic.rust.ui.components.BlurredAlbumBackdrop
import com.ytmusic.rust.ui.components.FormattedReleaseNotes
import com.ytmusic.rust.ui.components.LiquidGlassSlider
import com.ytmusic.rust.ui.components.liquidGlass
import com.ytmusic.rust.ui.theme.LocalCoverPalette
import com.ytmusic.rust.ui.theme.YtBlack
import com.ytmusic.rust.ui.theme.YtDivider
import com.ytmusic.rust.ui.theme.YtRed
import com.ytmusic.rust.ui.theme.YtSurface
import com.ytmusic.rust.ui.theme.YtTextPrimary
import com.ytmusic.rust.ui.theme.YtTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.ytmusic_core.AccountInfo
import uniffi.ytmusic_core.YtMusicEngine
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Granular, recycled LazyColumn Settings screen (no nested Haze inside mainHazeState)
 * engineered for steady 120 FPS scrolling.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    engine: YtMusicEngine,
    settings: PlayerSettings,
    accountInfo: AccountInfo,
    currentArtworkUrl: String?,
    retapTick: Int = 0,
    onOpenAccount: () -> Unit,
    onHistoryCleared: () -> Unit = {},
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cachedBytes by remember { mutableLongStateOf(0L) }
    var showApiKeys by remember { mutableStateOf(false) }
    var showPreferredMenu by remember { mutableStateOf(false) }
    var activeCategory by remember { mutableStateOf(AppScreenCache.activeSettingsCategory) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadDetail by remember { mutableStateOf("") }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var manualCheckStatus by remember { mutableStateOf<String?>(null) }
    var showCustomUpdateIntervalDialog by remember { mutableStateOf(false) }
    var customIntervalInDays by remember {
        mutableStateOf(settings.updateCheckCustomHours >= 24 && settings.updateCheckCustomHours % 24 == 0)
    }
    var customIntervalInput by remember {
        mutableStateOf(
            if (settings.updateCheckCustomHours >= 24 && settings.updateCheckCustomHours % 24 == 0) {
                (settings.updateCheckCustomHours / 24).toString()
            } else {
                settings.updateCheckCustomHours.coerceIn(12, 720).toString()
            }
        )
    }
    var showVersionChangelog by remember { mutableStateOf(false) }
    var loadingVersionChangelog by remember { mutableStateOf(false) }
    var versionChangelogBlocks by remember { mutableStateOf<List<ReleaseNoteBlock>>(emptyList()) }
    var versionChangelogIsRemote by remember { mutableStateOf(true) }
    var showCustomLimitDialog by remember { mutableStateOf(false) }
    var customLimitInput by remember { mutableStateOf(settings.autoDownloadLimit.coerceAtLeast(50).toString()) }
    var showRegenDialog by remember { mutableStateOf(false) }
    val dlStats by TrackDownloadManager.stats.collectAsState()
    val dlSyncMsg by TrackDownloadManager.autoSyncMessage.collectAsState()
    val isRegenerating by TrackDownloadManager.isRegenerating.collectAsState()
    val pendingUpdateInfo by AppUpdater.pendingUpdate.collectAsState()
    LaunchedEffect(pendingUpdateInfo?.tagName) {
        downloadedApkFile = null
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            onToast("No se pudo abrir el enlace")
        }
    }

    fun selectCategory(cat: String?) {
        activeCategory = cat
        AppScreenCache.activeSettingsCategory = cat
    }

    BackHandler(enabled = activeCategory != null) {
        selectCategory(null)
    }

    var handledRetap by remember { mutableIntStateOf(retapTick) }
    LaunchedEffect(retapTick) {
        if (retapTick > handledRetap) {
            handledRetap = retapTick
            selectCategory(null)
        }
    }

    LaunchedEffect(Unit) {
        cachedBytes = withContext(Dispatchers.IO) {
            AudioCacheManager.getTotalCachedBytes(context)
        }
    }

    val glass = settings.liquidGlassEnabled
    val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU
    val chipShape = if (isMatYou) CircleShape else FilterChipDefaults.shape
    val chipSelectedLabel = if (isMatYou) {
        LocalCoverPalette.current?.onPrimary ?: Color(0xFF101218)
    } else {
        Color.White
    }
    val cardMod = Modifier
        .fillMaxWidth()
        .liquidGlass(
            enabled = glass,
            shape = RoundedCornerShape(if (isMatYou) 28.dp else 16.dp),
            hazeState = null,
            blurDp = settings.liquidGlassBlurDp,
            transparency = settings.liquidGlassTransparency,
            elevated = false,
            fallbackColor = YtSurface
        )
        .padding(14.dp)

    val metaById = remember { ALL_LYRICS_PROVIDERS.associateBy { it.id } }

    AnimatedContent(
        targetState = activeCategory,
        transitionSpec = {
            val dur = settings.tabTransitionMs.coerceIn(0, 600)
            if (dur == 0) {
                EnterTransition.None togetherWith ExitTransition.None
            } else if (targetState != null) {
                (fadeIn(tween(dur, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(dur, easing = FastOutSlowInEasing)) { it / 5 }) togetherWith
                    (fadeOut(tween((dur * 0.8f).toInt().coerceAtLeast(1))) +
                        slideOutHorizontally(tween(dur, easing = FastOutSlowInEasing)) { -it / 8 })
            } else {
                (fadeIn(tween(dur, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(dur, easing = FastOutSlowInEasing)) { -it / 8 }) togetherWith
                    (fadeOut(tween((dur * 0.8f).toInt().coerceAtLeast(1))) +
                        slideOutHorizontally(tween(dur, easing = FastOutSlowInEasing)) { it / 5 })
            }
        },
        label = "settingsSubPageAnim",
        modifier = Modifier
            .fillMaxSize()
            .background(YtBlack)
    ) { cat ->
        if (cat == null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(YtBlack),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 184.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "title", contentType = "title") {
                    Text(
                        text = "Ajustes",
                        color = YtTextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                item(key = "grp_appearance", contentType = "group_hdr") {
                    SettingsGroupCard(
                        icon = Icons.Filled.AutoAwesome,
                        iconBg = Color(0xFF7B4DFF),
                        title = "Personalización y apariencia",
                        summary = "${settings.visualStyle.label} • ${settings.backgroundTheme.label} • ${settings.coverStyle.label}",
                        glass = glass,
                        settings = settings,
                        onClick = { selectCategory("appearance") }
                    )
                }
                item(key = "grp_interface", contentType = "group_hdr") {
                    SettingsGroupCard(
                        icon = Icons.Filled.Tune,
                        iconBg = Color(0xFF0091EA),
                        title = "Interfaz y navegación",
                        summary = "Mini-reproductor (${settings.miniPlayerButtons.size}) • Transición ${settings.tabTransitionMs} ms",
                        glass = glass,
                        settings = settings,
                        onClick = { selectCategory("interface") }
                    )
                }
                item(key = "grp_lyrics", contentType = "group_hdr") {
                    SettingsGroupCard(
                        icon = Icons.Filled.Lyrics,
                        iconBg = Color(0xFFE91E63),
                        title = "Letras y fuentes",
                        summary = "${if (settings.wordByWordKaraoke) "Karaoke" else "Estándar"} • ${settings.enabledProviders.size} fuentes activas",
                        glass = glass,
                        settings = settings,
                        onClick = { selectCategory("lyrics") }
                    )
                }
                item(key = "grp_playback", contentType = "group_hdr") {
                    SettingsGroupCard(
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        iconBg = Color(0xFFFF6D00),
                        title = "Reproducción y cola",
                        summary = "Autoplay ${if (settings.autoplayEnabled) "sí" else "no"} • Precarga ${settings.preloadCount} • ${formatCacheSizeMb(settings.maxCacheMb)}",
                        glass = glass,
                        settings = settings,
                        onClick = { selectCategory("playback") }
                    )
                }
                item(key = "grp_downloads", contentType = "group_hdr") {
                    val dlSizeMb = String.format(Locale.US, "%.1f", dlStats.totalSizeBytes / (1024f * 1024f))
                    SettingsGroupCard(
                        icon = Icons.Filled.Download,
                        iconBg = Color(0xFF00C853),
                        title = "Descargas y sin conexión",
                        summary = "Manual ${if (settings.downloadsEnabled) "activa" else "no"} • Auto ${if (settings.autoDownloadEnabled) "${settings.autoDownloadLimit}" else "off"} • $dlSizeMb MB",
                        glass = glass,
                        settings = settings,
                        onClick = { selectCategory("downloads") }
                    )
                }
                item(key = "grp_account", contentType = "group_hdr") {
                    SettingsGroupCard(
                        icon = Icons.Filled.Person,
                        iconBg = Color(0xFF00BFA5),
                        title = "Cuenta y datos",
                        summary = if (accountInfo.signedIn) (accountInfo.name ?: "Sesión activa") else "Sin sesión iniciada",
                        glass = glass,
                        settings = settings,
                        avatarUrl = if (accountInfo.signedIn) accountInfo.avatarUrl else null,
                        onClick = { selectCategory("account") }
                    )
                }
                item(key = "grp_about", contentType = "group_hdr") {
                    SettingsGroupCard(
                        icon = Icons.Filled.Info,
                        iconBg = Color(0xFF448AFF),
                        title = "Acerca de",
                        summary = if (pendingUpdateInfo != null) {
                            "Nueva versión ${pendingUpdateInfo!!.tagName} disponible • Toca para actualizar"
                        } else {
                            "Rust Music v${BuildConfig.VERSION_NAME} • Actualizaciones y créditos"
                        },
                        glass = glass,
                        settings = settings,
                        onClick = { selectCategory("about") }
                    )
                }
            }
        } else {
            val (catTitle, catIcon, catColor) = when (cat) {
                "appearance" -> Triple("Personalización y apariencia", Icons.Filled.AutoAwesome, Color(0xFF7B4DFF))
                "interface" -> Triple("Interfaz y navegación", Icons.Filled.Tune, Color(0xFF0091EA))
                "lyrics" -> Triple("Letras y fuentes", Icons.Filled.Lyrics, Color(0xFFE91E63))
                "playback" -> Triple("Reproducción y cola", Icons.AutoMirrored.Filled.QueueMusic, Color(0xFFFF6D00))
                "downloads" -> Triple("Descargas y sin conexión", Icons.Filled.Download, Color(0xFF00C853))
                "about" -> Triple("Acerca de", Icons.Filled.Info, Color(0xFF448AFF))
                else -> Triple("Cuenta y datos", Icons.Filled.Person, Color(0xFF00BFA5))
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(YtBlack)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectCategory(null) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = YtTextPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(if (isMatYou) CircleShape else RoundedCornerShape(9.dp))
                            .background(catColor.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(catIcon, contentDescription = null, tint = catColor, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = catTitle,
                        color = YtTextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(YtBlack),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 184.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (cat == "appearance") {
        item(key = "app_visual_style", contentType = "card_chips") {
            val coverPalette = LocalCoverPalette.current
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Estilo visual", color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VisualStyle.entries.forEach { st ->
                        AdaptiveFilterChip(
                            selected = settings.visualStyle == st,
                            onClick = { AppSettingsStore.update { s -> s.copy(visualStyle = st) } },
                            label = st.label
                        )
                    }
                }
                if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
                    HorizontalDivider(color = YtDivider)
                    ToggleRow(
                        title = "Aplicar color de portada a toda la app",
                        subtitle = "Desactívalo para adaptar colores solo dentro del reproductor",
                        checked = settings.materialYouGlobal,
                        onCheckedChange = { AppSettingsStore.update { s -> s.copy(materialYouGlobal = it) } }
                    )
                    if (coverPalette != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Paleta actual:", color = YtTextSecondary, fontSize = 11.sp)
                            listOf(coverPalette.primaryAccent, coverPalette.primaryContainer, coverPalette.surfaceTint).forEach { col ->
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(col)
                                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                )
                            }
                        }
                    }
                }
                if (settings.visualStyle == VisualStyle.LIQUID_GLASS) {
                    HorizontalDivider(color = YtDivider)
                    ToggleRow(
                        title = "Acento dinámico de la portada",
                        subtitle = "Tiñe los acentos de la app con el color dominante de la carátula",
                        checked = settings.liquidGlassCoverAccent,
                        onCheckedChange = { AppSettingsStore.update { s -> s.copy(liquidGlassCoverAccent = it) } }
                    )
                }
            }
        }

        item(key = "app_theme_colors", contentType = "card_chips") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Color de fondo", color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppBackgroundTheme.entries.forEach { bg ->
                        val selected = settings.backgroundTheme == bg
                        val bgChipShape = if (isMatYou) CircleShape else RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .clip(bgChipShape)
                                .background(if (selected) YtRed.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.06f))
                                .border(
                                    width = if (selected) 1.3.dp else 0.7.dp,
                                    color = if (selected) YtRed else Color.White.copy(alpha = 0.16f),
                                    shape = bgChipShape
                                )
                                .clickable { AppSettingsStore.update { s -> s.copy(backgroundTheme = bg) } }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(bg.backgroundHex))
                                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                            )
                            Text(bg.label, color = YtTextPrimary, fontSize = 12.sp)
                        }
                    }
                }
                HorizontalDivider(color = YtDivider)
                Text("Color de acento", color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppAccentColor.entries.forEach { ac ->
                        val selected = settings.accentColor == ac
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(ac.colorHex))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    AppSettingsStore.update { s -> s.copy(accentColor = ac) }
                                    onToast("Acento: ${ac.label}")
                                }
                        )
                    }
                }
            }
        }

        item(key = "app_preview", contentType = "card_preview") {
            val coverPalette = LocalCoverPalette.current
            if (settings.visualStyle == VisualStyle.LIQUID_GLASS) {
                // Fast flicker-free preview with ZERO nested Haze inside mainHazeState
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(162.dp)
                        .clip(RoundedCornerShape(22.dp))
                ) {
                    BlurredAlbumBackdrop(
                        artworkUrl = currentArtworkUrl,
                        backdropBlurPercent = settings.backdropBlurPercent,
                        transparency = settings.liquidGlassTransparency,
                        liquidGlassEnabled = true,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    enabled = true,
                                    shape = RoundedCornerShape(20.dp),
                                    hazeState = null,
                                    transparency = settings.liquidGlassTransparency,
                                    elevated = true
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Vista previa Liquid Glass",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Fondo ${settings.backdropBlurPercent.toInt()}% • Cristal ${settings.liquidGlassBlurDp.toInt()} dp • ${(settings.liquidGlassTransparency * 100).toInt()}%",
                                        color = Color.White.copy(alpha = 0.82f),
                                        fontSize = 10.sp
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .liquidGlass(
                                            enabled = true,
                                            shape = CircleShape,
                                            hazeState = null,
                                            transparency = settings.liquidGlassTransparency,
                                            elevated = true,
                                            borderWidth = 0.9.dp
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            LiquidGlassSlider(
                                value = 0.58f,
                                onValueChange = {},
                                glassEnabled = true,
                                transparency = settings.liquidGlassTransparency
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    enabled = true,
                                    shape = RoundedCornerShape(22.dp),
                                    hazeState = null,
                                    transparency = settings.liquidGlassTransparency,
                                    elevated = true
                                )
                                .padding(vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Home, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Icon(Icons.Filled.Search, null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(18.dp))
                            Icon(Icons.Filled.LibraryMusic, null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else {
                val pContainer = if (settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null) {
                    coverPalette.primaryContainer
                } else {
                    Color(settings.backgroundTheme.surfaceVariantHex)
                }
                val pAccent = if (settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null) {
                    coverPalette.primaryAccent
                } else {
                    YtRed
                }
                val pOnAccent = if (settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null) {
                    coverPalette.onPrimary
                } else {
                    Color.White
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (isMatYou) 28.dp else 18.dp))
                        .background(pContainer)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Vista previa ${settings.visualStyle.label}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${settings.backgroundTheme.label} • Fondo difuminado ${settings.backdropBlurPercent.toInt()}%",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 10.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(if (isMatYou) RoundedCornerShape(12.dp) else CircleShape)
                                .background(pAccent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, tint = pOnAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                    LiquidGlassSlider(
                        value = 0.58f,
                        onValueChange = {},
                        glassEnabled = false,
                        accentColor = pAccent,
                        expressiveM3 = isMatYou,
                        inactiveTrackColor = if (isMatYou) pAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.22f)
                    )
                }
            }
        }

        item(key = "app_sliders", contentType = "card_sliders") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (settings.liquidGlassEnabled) {
                    SliderBlock(
                        label = "Desenfoque del cristal (Liquid Glass)",
                        valueText = "${settings.liquidGlassBlurDp.toInt()} dp",
                        value = settings.liquidGlassBlurDp,
                        valueRange = 0f..32f,
                        defaultValue = 18f,
                        onReset = { AppSettingsStore.update { s -> s.copy(liquidGlassBlurDp = 18f) } },
                        onValueChange = { AppSettingsStore.update { s -> s.copy(liquidGlassBlurDp = it) } }
                    )
                    SliderBlock(
                        label = "Transparencia del cristal",
                        valueText = "${(settings.liquidGlassTransparency * 100).toInt()}%",
                        value = settings.liquidGlassTransparency,
                        valueRange = 0.10f..0.95f,
                        defaultValue = 0.65f,
                        onReset = { AppSettingsStore.update { s -> s.copy(liquidGlassTransparency = 0.65f) } },
                        onValueChange = { AppSettingsStore.update { s -> s.copy(liquidGlassTransparency = it) } }
                    )
                }
                SliderBlock(
                    label = "Difuminado de la carátula de fondo",
                    valueText = "${settings.backdropBlurPercent.toInt()}%",
                    value = settings.backdropBlurPercent,
                    valueRange = 0f..100f,
                    defaultValue = 75f,
                    onReset = { AppSettingsStore.update { s -> s.copy(backdropBlurPercent = 75f) } },
                    onValueChange = { AppSettingsStore.update { s -> s.copy(backdropBlurPercent = it) } }
                )
            }
        }

        item(key = "app_cover_style", contentType = "card_chips") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Estilo de carátula", color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CoverStyle.entries.forEach { style ->
                        AdaptiveFilterChip(
                            selected = settings.coverStyle == style,
                            onClick = { AppSettingsStore.update { s -> s.copy(coverStyle = style) } },
                            label = style.label
                        )
                    }
                }
                if (settings.coverStyle == CoverStyle.APPLE_FULL_BLEED) {
                    SliderBlock(
                        label = "Altura de la portada completa",
                        subtitle = "Ajusta el alto de la carátula (57% predeterminado)",
                        valueText = "${(settings.coverHeightFraction * 100).roundToInt()}%",
                        value = settings.coverHeightFraction,
                        valueRange = 0.45f..0.68f,
                        defaultValue = 0.57f,
                        onReset = { AppSettingsStore.update { s -> s.copy(coverHeightFraction = 0.57f) } },
                        onValueChange = { AppSettingsStore.update { s -> s.copy(coverHeightFraction = it) } }
                    )
                    SliderBlock(
                        label = "Extensión del difuminado de portada",
                        subtitle = "Controla cuánto se extiende el difuminado hacia afuera debajo de la carátula completa",
                        valueText = "${(settings.coverFadeIntensity * 100).toInt()}%",
                        value = settings.coverFadeIntensity,
                        valueRange = 0f..1f,
                        defaultValue = 0.30f,
                        onReset = { AppSettingsStore.update { s -> s.copy(coverFadeIntensity = 0.30f) } },
                        onValueChange = { AppSettingsStore.update { s -> s.copy(coverFadeIntensity = it) } }
                    )
                }
                HorizontalDivider(color = YtDivider)
                ToggleRow(
                    title = "Carátulas animadas",
                    subtitle = "Reproduce portadas en movimiento (Apple Music HLS) en silencio mientras ves el reproductor",
                    checked = settings.animatedCoversEnabled,
                    onCheckedChange = { AppSettingsStore.update { s -> s.copy(animatedCoversEnabled = it) } }
                )
                if (settings.animatedCoversEnabled) {
                    ToggleRow(
                        title = "Carátulas animadas solo con Wi-Fi",
                        subtitle = "Ahorra datos móviles mostrando la portada estática fuera de Wi-Fi",
                        checked = settings.animatedCoversWifiOnly,
                        onCheckedChange = { AppSettingsStore.update { s -> s.copy(animatedCoversWifiOnly = it) } }
                    )
                }
            }
        }
        } // end appearance group

        if (cat == "interface") {
        item(key = "app_mini_buttons", contentType = "card_mini_buttons") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Botones del mini-reproductor (${settings.miniPlayerButtons.size}/3)",
                    color = YtTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "Ordena de izquierda a derecha o añade/quita accesos rápidos",
                    color = YtTextSecondary,
                    fontSize = 11.sp
                )
                // Live Mini-Player preview bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            enabled = glass,
                            shape = RoundedCornerShape(16.dp),
                            hazeState = null,
                            transparency = settings.liquidGlassTransparency,
                            elevated = true,
                            fallbackColor = Color(0xFF1A1A1A)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.White.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Vista previa", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("Orden actual", color = Color.White.copy(alpha = 0.68f), fontSize = 10.sp, maxLines = 1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        settings.miniPlayerButtons.take(3).forEach { btn ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .liquidGlass(
                                        enabled = glass,
                                        shape = CircleShape,
                                        hazeState = null,
                                        transparency = settings.liquidGlassTransparency,
                                        elevated = btn == MiniPlayerButton.PLAY_PAUSE,
                                        borderWidth = 0.75.dp,
                                        fallbackColor = Color.White.copy(alpha = 0.14f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = miniPlayerButtonIcon(btn),
                                    contentDescription = btn.label,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    "Activos (izquierda → derecha)",
                    color = YtTextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    settings.miniPlayerButtons.forEachIndexed { idx, btn ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(if (isMatYou) 20.dp else 12.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${idx + 1}.",
                                color = YtTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(18.dp)
                            )
                            Icon(miniPlayerButtonIcon(btn), null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(btn.label, color = YtTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = { AppSettingsStore.moveMiniPlayerButton(btn, -1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Filled.ChevronLeft,
                                    contentDescription = "Mover izquierda",
                                    tint = if (idx > 0) Color.White else Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { AppSettingsStore.moveMiniPlayerButton(btn, 1) },
                                enabled = idx < settings.miniPlayerButtons.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Filled.ChevronRight,
                                    contentDescription = "Mover derecha",
                                    tint = if (idx < settings.miniPlayerButtons.lastIndex) Color.White else Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { AppSettingsStore.removeMiniPlayerButton(btn)?.let(onToast) },
                                enabled = settings.miniPlayerButtons.size > 1,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Quitar",
                                    tint = if (settings.miniPlayerButtons.size > 1) Color(0xFFFF8A80) else Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                val availableButtons = MiniPlayerButton.entries.filterNot { it in settings.miniPlayerButtons }
                if (availableButtons.isNotEmpty()) {
                    Text("Añadir botón", color = YtTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableButtons.forEach { btn ->
                            AdaptiveFilterChip(
                                selected = false,
                                onClick = { AppSettingsStore.addMiniPlayerButton(btn)?.let(onToast) },
                                label = btn.label,
                                leadingIcon = Icons.Filled.Add
                            )
                        }
                    }
                }
            }
        }

        item(key = "app_toggles", contentType = "card_toggles") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToggleRow(
                    title = "Barra de volumen integrada",
                    subtitle = "Control de volumen en la portada completa",
                    checked = settings.showVolumeSlider,
                    onCheckedChange = { AppSettingsStore.update { s -> s.copy(showVolumeSlider = it) } }
                )
                HorizontalDivider(color = YtDivider)
                ToggleRow(
                    title = "Insignia de calidad de audio",
                    subtitle = "Muestra códec y bitrate (ej. AAC • 131 kbps)",
                    checked = settings.showQualityBadge,
                    onCheckedChange = { AppSettingsStore.update { s -> s.copy(showQualityBadge = it) } }
                )
                HorizontalDivider(color = YtDivider)
                ToggleRow(
                    title = "Sugerencias dinámicas en búsqueda",
                    subtitle = "Rota artistas, canciones y álbumes según tus gustos (o tendencias sin sesión)",
                    checked = settings.dynamicSearchPlaceholder,
                    onCheckedChange = { AppSettingsStore.update { s -> s.copy(dynamicSearchPlaceholder = it) } }
                )
            }
        }

        item(key = "app_performance_mode", contentType = "card_chips") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Modo de rendimiento",
                    color = YtTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "En Automático se mantiene todo al máximo en equipos normales y se suavizan efectos solo en teléfonos con poca RAM o animaciones del sistema desactivadas.",
                    color = YtTextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PerformanceMode.entries.forEach { mode ->
                        AdaptiveFilterChip(
                            selected = settings.performanceMode == mode,
                            onClick = {
                                AppSettingsStore.update { s -> s.copy(performanceMode = mode) }
                                onToast("Rendimiento: ${mode.label}")
                            },
                            label = mode.label
                        )
                    }
                }
            }
        }

        item(key = "app_tab_transition", contentType = "card_sliders") {
            val ms = settings.tabTransitionMs
            val speedLabel = when {
                ms == 0 -> "Instantánea (0 ms)"
                ms <= 160 -> "Rápida ($ms ms)"
                ms <= 300 -> "Normal ($ms ms)"
                else -> "Suave ($ms ms)"
            }
            Box(modifier = cardMod) {
                SliderBlock(
                    label = "Velocidad de transición entre pestañas",
                    subtitle = "Ajusta la duración al cambiar entre Inicio, Buscar, Biblioteca y Ajustes",
                    valueText = speedLabel,
                    value = ms.toFloat(),
                    valueRange = 0f..600f,
                    defaultValue = 220f,
                    onReset = { AppSettingsStore.update { s -> s.copy(tabTransitionMs = 220) } },
                    onValueChange = { raw ->
                        val snapped = ((raw / 10f).roundToInt() * 10).coerceIn(0, 600)
                        AppSettingsStore.update { s -> s.copy(tabTransitionMs = snapped) }
                    }
                )
            }
        }

        item(key = "app_recent_searches_limit", contentType = "card_sliders") {
            Box(modifier = cardMod) {
                SliderBlock(
                    label = "Búsquedas recientes visibles",
                    subtitle = "Cantidad de búsquedas recientes mostradas al abrir Buscar",
                    valueText = "${settings.recentSearchesLimit} elementos",
                    value = settings.recentSearchesLimit.toFloat(),
                    valueRange = 2f..15f,
                    defaultValue = 5f,
                    onReset = { AppSettingsStore.update { s -> s.copy(recentSearchesLimit = 5) } },
                    onValueChange = { raw ->
                        val snapped = raw.roundToInt().coerceIn(2, 15)
                        AppSettingsStore.update { s -> s.copy(recentSearchesLimit = snapped) }
                    }
                )
            }
        }

        item(key = "home_shelf_layout_cfg", contentType = "card_chips") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Diseño de apartados en Inicio",
                            color = YtTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Elige Cuadros o Lista de 4 para cada categoría de Inicio",
                            color = YtTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                HomeShelfCategory.entries.forEachIndexed { idx, category ->
                    val curStyle = settings.homeShelfStyles[category.key] ?: category.defaultStyle
                    if (idx > 0) HorizontalDivider(color = YtDivider)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = category.label,
                            color = YtTextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = category.description,
                            color = YtTextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HomeShelfStyle.entries.forEach { st ->
                                AdaptiveFilterChip(
                                    selected = curStyle == st,
                                    onClick = { AppSettingsStore.setHomeCategoryStyle(category, st) },
                                    label = st.label
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        AppSettingsStore.resetHomeShelfStyles()
                        onToast("Diseño de apartados restablecido")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Restablecer predeterminados", color = YtTextPrimary, fontSize = 12.sp)
                }
            }
        }
        } // end interface group

        if (cat == "lyrics") {
        item(key = "lyrics_opts", contentType = "card_chips") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToggleRow(
                    title = "Karaoke palabra por palabra",
                    subtitle = "Resalta sílabas en PaxSenix Apple Music, LRC.red TTML y NetEase YRC",
                    checked = settings.wordByWordKaraoke,
                    onCheckedChange = { AppSettingsStore.update { s -> s.copy(wordByWordKaraoke = it) } }
                )
                HorizontalDivider(color = YtDivider)
                Text("Tamaño de fuente", color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LyricsFontSize.entries.forEach { sz ->
                        AdaptiveFilterChip(
                            selected = settings.lyricsFontSize == sz,
                            onClick = { AppSettingsStore.update { s -> s.copy(lyricsFontSize = sz) } },
                            label = sz.label
                        )
                    }
                }
                HorizontalDivider(color = YtDivider)
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPreferredMenu = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Fuente preferida fija", color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            val label = settings.preferredLyricsProvider?.let { id ->
                                ALL_LYRICS_PROVIDERS.firstOrNull { it.id == id }?.displayName ?: id
                            } ?: "Automático (usa orden de prioridad)"
                            Text(label, color = YtTextSecondary, fontSize = 12.sp)
                        }
                        Icon(Icons.Filled.ExpandMore, null, tint = YtTextSecondary)
                    }
                }
            }
        }

        item(key = "lyrics_prov_hdr", contentType = "sub_hdr") {
            Text(
                "Prioridad y activación de fuentes",
                color = YtTextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        // Each provider row is recycled individually for smooth 120 FPS scrolling
        itemsIndexed(
            items = settings.providerOrder,
            key = { _, id -> "prov_$id" },
            contentType = { _, _ -> "provider_row" }
        ) { idx, id ->
            val meta = metaById[id] ?: return@itemsIndexed
            val enabled = id in settings.enabledProviders
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        enabled = glass,
                        shape = RoundedCornerShape(if (isMatYou) 22.dp else 14.dp),
                        hazeState = null,
                        transparency = settings.liquidGlassTransparency,
                        elevated = false,
                        borderWidth = 0.7.dp,
                        fallbackColor = YtSurface
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${idx + 1}. ${meta.displayName}",
                        color = if (enabled) YtTextPrimary else YtTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = meta.description,
                        color = YtTextSecondary.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { AppSettingsStore.moveProvider(id, -1) },
                    enabled = idx > 0,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Filled.ArrowUpward,
                        contentDescription = "Subir",
                        tint = if (idx > 0) Color.White else Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = { AppSettingsStore.moveProvider(id, 1) },
                    enabled = idx < settings.providerOrder.lastIndex,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Filled.ArrowDownward,
                        contentDescription = "Bajar",
                        tint = if (idx < settings.providerOrder.lastIndex) Color.White else Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { AppSettingsStore.toggleProvider(id, it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = YtRed)
                )
            }
        }

        item(key = "lyrics_apikeys_clear", contentType = "card_apikeys") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showApiKeys = !showApiKeys }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Key, null, tint = YtTextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Claves API y servidores propios (opcional)",
                        color = YtTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(if (showApiKeys) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = YtTextSecondary)
                }

                AnimatedVisibility(visible = showApiKeys) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = YtRed,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedLabelColor = Color.White,
                            unfocusedLabelColor = YtTextSecondary
                        )
                        OutlinedTextField(
                            value = settings.paxsenixApiKey,
                            onValueChange = { key ->
                                AppSettingsStore.update { s ->
                                    val set = if (key.isNotBlank()) s.enabledProviders + "paxsenix_ext" else s.enabledProviders
                                    s.copy(paxsenixApiKey = key, enabledProviders = set)
                                }
                            },
                            label = { Text("PaxSenix API Key (Spotify / Musixmatch)") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.betterLyricsApiUrl,
                            onValueChange = { url ->
                                AppSettingsStore.update { s ->
                                    val set = if (url.isNotBlank()) s.enabledProviders + "betterlyrics_api" else s.enabledProviders
                                    s.copy(betterLyricsApiUrl = url, enabledProviders = set)
                                }
                            },
                            label = { Text("BetterLyrics API URL") },
                            placeholder = { Text("https://lyrics-api.boidu.dev/getLyrics", fontSize = 12.sp) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.betterLyricsApiKey,
                            onValueChange = { key ->
                                AppSettingsStore.update { s ->
                                    val set = if (key.isNotBlank()) s.enabledProviders + "betterlyrics_api" else s.enabledProviders
                                    s.copy(betterLyricsApiKey = key, enabledProviders = set)
                                }
                            },
                            label = { Text("BetterLyrics X-API-Key") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.simpMusicApiUrl,
                            onValueChange = { url ->
                                AppSettingsStore.update { s ->
                                    val set = if (url.isNotBlank()) s.enabledProviders + "simpmusic" else s.enabledProviders
                                    s.copy(simpMusicApiUrl = url, enabledProviders = set)
                                }
                            },
                            label = { Text("SimpMusic API URL") },
                            placeholder = { Text("https://tu-instancia-simpmusic.tld", fontSize = 12.sp) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        engine.clearLyricsCache()
                        onToast("Caché de letras limpiada")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.DeleteOutline, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Limpiar caché de letras", color = Color.White)
                }
            }
        }
        } // end lyrics group

        if (cat == "playback") {
        item(key = "playback_preload", contentType = "card_chips") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToggleRow(
                    title = "Priorizar audio de estudio sobre videos",
                    subtitle = "Si reproduces un videoclip oficial, busca y reproduce la versión limpia del álbum cuando exista coincidencia exacta",
                    checked = settings.preferStudioAudio,
                    onCheckedChange = { AppSettingsStore.update { s -> s.copy(preferStudioAudio = it) } }
                )
                HorizontalDivider(color = YtDivider)
                ToggleRow(
                    title = "Reproducción sin pausas (Gapless)",
                    subtitle = "Mantiene la continuidad del audio entre pistas conectadas en álbumes (prioriza Opus nativo y recorta silencios de codificador)",
                    checked = settings.gaplessPlaybackEnabled,
                    onCheckedChange = { AppSettingsStore.update { s -> s.copy(gaplessPlaybackEnabled = it) } }
                )
                HorizontalDivider(color = YtDivider)
                ToggleRow(
                    title = "Reproducción automática (Autoplay)",
                    subtitle = "Al terminar una radio, álbum o playlist, añade canciones relacionadas automáticamente",
                    checked = settings.autoplayEnabled,
                    onCheckedChange = { AppSettingsStore.update { s -> s.copy(autoplayEnabled = it) } }
                )
                HorizontalDivider(color = YtDivider)
                ToggleRow(
                    title = "Precargar letras en segundo plano",
                    subtitle = "Carga la letra de la canción actual y las siguientes para abrirla al instante",
                    checked = settings.preloadLyrics,
                    onCheckedChange = { AppSettingsStore.update { s -> s.copy(preloadLyrics = it) } }
                )
                HorizontalDivider(color = YtDivider)
                Text("Precargar siguientes canciones", color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (0..5).forEach { count ->
                        AdaptiveFilterChip(
                            selected = settings.preloadCount == count,
                            onClick = { AppSettingsStore.update { s -> s.copy(preloadCount = count) } },
                            label = if (count == 0) "Ninguna" else "$count"
                        )
                    }
                }
            }
        }

        item(key = "playback_queue_swipes", contentType = "card_chips") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Deslizar a la izquierda en la cola",
                    color = YtTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QueueSwipeAction.entries.forEach { action ->
                        AdaptiveFilterChip(
                            selected = settings.queueSwipeLeftAction == action,
                            onClick = { AppSettingsStore.update { s -> s.copy(queueSwipeLeftAction = action) } },
                            label = action.label
                        )
                    }
                }
                HorizontalDivider(color = YtDivider)
                Text(
                    "Deslizar a la derecha en la cola",
                    color = YtTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QueueSwipeAction.entries.forEach { action ->
                        AdaptiveFilterChip(
                            selected = settings.queueSwipeRightAction == action,
                            onClick = { AppSettingsStore.update { s -> s.copy(queueSwipeRightAction = action) } },
                            label = action.label
                        )
                    }
                }
            }
        }

        item(key = "playback_cache", contentType = "card_cache") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Límite de caché de audio", color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CACHE_SIZE_OPTIONS_MB.forEach { mb ->
                        AdaptiveFilterChip(
                            selected = settings.maxCacheMb == mb,
                            onClick = {
                                AppSettingsStore.update { s -> s.copy(maxCacheMb = mb) }
                                onToast("Límite cambiado a ${formatCacheSizeMb(mb)} (se aplica al reiniciar la app)")
                            },
                            label = formatCacheSizeMb(mb)
                        )
                    }
                }
                HorizontalDivider(color = YtDivider)
                val usedMb = String.format(Locale.US, "%.1f", cachedBytes / (1024f * 1024f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Caché de audio en disco", color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("$usedMb MB / ${formatCacheSizeMb(settings.maxCacheMb)} usados", color = YtTextSecondary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    AudioCacheManager.clearAll(context)
                                    cachedBytes = AudioCacheManager.getTotalCachedBytes(context)
                                }
                                onToast("Caché de audio limpiada")
                            }
                        }
                    ) {
                        Text("Limpiar", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
        } // end playback group

        if (cat == "downloads") {
            item(key = "dl_manual_card", contentType = "card_toggles") {
                val sizeMb = String.format(Locale.US, "%.1f", dlStats.totalSizeBytes / (1024f * 1024f))
                Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToggleRow(
                        title = "Habilitar descargas de música",
                        subtitle = "Muestra la opción de descargar canciones, álbumes y playlists (no descarga nada automáticamente)",
                        checked = settings.downloadsEnabled,
                        onCheckedChange = { AppSettingsStore.update { s -> s.copy(downloadsEnabled = it) } }
                    )
                    HorizontalDivider(color = YtDivider)
                    ToggleRow(
                        title = "Descargar solo con Wi-Fi",
                        subtitle = "Evita usar datos móviles para descargas manuales y automáticas",
                        checked = settings.downloadWifiOnly,
                        onCheckedChange = {
                            AppSettingsStore.update { s -> s.copy(downloadWifiOnly = it) }
                            if (!it && settings.autoDownloadEnabled) {
                                TrackDownloadManager.syncAutoDownloadsIfNeeded()
                            }
                        }
                    )
                    HorizontalDivider(color = YtDivider)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Almacenamiento offline completo (fuera de caché LRU)",
                            color = YtTextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "${dlStats.completedCount}/${dlStats.totalCount} completadas (audio + letras + carátula + animada) • ${dlStats.autoCount} auto · ${dlStats.manualCount} propias • $sizeMb MB",
                            color = YtTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            item(key = "dl_auto_card", contentType = "card_chips") {
                Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToggleRow(
                        title = "Descarga automática en playlist local",
                        subtitle = "Crea una playlist local exclusiva «Descargas» (no se sube a tu cuenta de Google). Cualquier descarga manual nueva se suma a esa misma lista.",
                        checked = settings.autoDownloadEnabled,
                        onCheckedChange = { enabled ->
                            AppSettingsStore.update { s -> s.copy(autoDownloadEnabled = enabled) }
                            if (enabled) {
                                TrackDownloadManager.syncAutoDownloadsIfNeeded()
                                onToast("Playlist local automática activada (${settings.autoDownloadLimit} canciones)")
                            }
                        }
                    )
                    if (!dlSyncMsg.isNullOrBlank()) {
                        Text(
                            text = dlSyncMsg!!,
                            color = if (isMatYou) LocalCoverPalette.current?.primaryAccent ?: YtRed else Color(0xFF69F0AE),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    HorizontalDivider(color = YtDivider)
                    ToggleRow(
                        title = "Combinar con recomendaciones",
                        subtitle = "Desactivado: usa solo tus Me gusta y más reproducidas. Activado: mezcla con recomendaciones afines para completar el límite.",
                        checked = settings.autoDownloadIncludeRecommendations,
                        onCheckedChange = { enabled ->
                            AppSettingsStore.update { s -> s.copy(autoDownloadIncludeRecommendations = enabled) }
                            if (settings.autoDownloadEnabled) {
                                TrackDownloadManager.syncAutoDownloadsIfNeeded()
                            }
                            onToast(if (enabled) "Se combinarán con recomendaciones" else "Solo Me gusta y más reproducidas")
                        }
                    )
                    HorizontalDivider(color = YtDivider)
                    Text(
                        "Cantidad de canciones de la playlist (mínimo 50)",
                        color = YtTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Si ya descargaste canciones manuales y amplías el límite, solo se descargarán las restantes para completar la meta. Actual: ${settings.autoDownloadLimit}",
                        color = YtTextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AUTO_DOWNLOAD_PRESET_LIMITS.forEach { limitVal ->
                            AdaptiveFilterChip(
                                selected = settings.autoDownloadLimit == limitVal,
                                onClick = {
                                    AppSettingsStore.update { s -> s.copy(autoDownloadLimit = limitVal) }
                                    if (settings.autoDownloadEnabled) {
                                        TrackDownloadManager.syncAutoDownloadsIfNeeded()
                                    }
                                    onToast("Límite actualizado a $limitVal canciones")
                                },
                                label = "$limitVal"
                            )
                        }
                        val isCustom = settings.autoDownloadLimit !in AUTO_DOWNLOAD_PRESET_LIMITS
                        AdaptiveFilterChip(
                            selected = isCustom,
                            onClick = {
                                customLimitInput = settings.autoDownloadLimit.coerceAtLeast(50).toString()
                                showCustomLimitDialog = true
                            },
                            label = if (isCustom) "${settings.autoDownloadLimit} (pers.)" else "Otro (≥50)"
                        )
                    }
                }
            }

            item(key = "dl_regen_card", contentType = "card_chips") {
                Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Renovación automática de la lista",
                        color = YtTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Borra periódicamente la playlist automática para generar una lista fresca con canciones nuevas.",
                        color = YtTextSecondary,
                        fontSize = 11.5.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AutoDownloadRegenerateInterval.entries.forEach { interval ->
                            AdaptiveFilterChip(
                                selected = settings.autoDownloadRegenerateInterval == interval,
                                onClick = {
                                    AppSettingsStore.update { s ->
                                        s.copy(
                                            autoDownloadRegenerateInterval = interval,
                                            lastAutoDownloadRegenMs = if (s.lastAutoDownloadRegenMs == 0L) {
                                                System.currentTimeMillis()
                                            } else {
                                                s.lastAutoDownloadRegenMs
                                            }
                                        )
                                    }
                                },
                                label = interval.label
                            )
                        }
                    }
                    HorizontalDivider(color = YtDivider)
                    ToggleRow(
                        title = "Conservar mis descargas propias al renovar",
                        subtitle = "Si se desactiva, la renovación automática también borrará tus descargas manuales",
                        checked = settings.autoDownloadRegenKeepManual,
                        onCheckedChange = { AppSettingsStore.update { s -> s.copy(autoDownloadRegenKeepManual = it) } }
                    )
                    Button(
                        enabled = !isRegenerating,
                        onClick = { showRegenDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = chipSelectedLabel),
                        shape = if (isMatYou) CircleShape else RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isRegenerating) {
                            CircularProgressIndicator(
                                color = chipSelectedLabel,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Renovando lista…", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(Icons.Filled.DeleteOutline, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Borrar y generar lista nueva ahora", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } // end downloads group

        if (cat == "account") {
        item(key = "account_card", contentType = "card_account") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (accountInfo.signedIn && !accountInfo.avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = accountInfo.avatarUrl,
                            contentDescription = accountInfo.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .border(1.2.dp, YtRed.copy(alpha = 0.55f), CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (accountInfo.signedIn) (accountInfo.name ?: "Cuenta de Google") else "Sin sesión iniciada",
                            color = YtTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (accountInfo.signedIn) (accountInfo.handle ?: "Sincronización activa") else "Inicia sesión para historial y playlists",
                            color = YtTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = onOpenAccount,
                        colors = ButtonDefaults.buttonColors(containerColor = if (accountInfo.signedIn) Color.White.copy(alpha = 0.16f) else YtRed)
                    ) {
                        Text(if (accountInfo.signedIn) "Gestionar" else "Iniciar", color = Color.White, fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = YtDivider)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { runCatching { engine.clearPlayHistory() } }
                                onHistoryCleared()
                                onToast("Historial local borrado")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Borrar historial", color = Color.White, fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { runCatching { engine.clearSearchHistory() } }
                                onToast("Búsquedas borradas")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Borrar búsquedas", color = Color.White, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
        } // end account group

        if (cat == "about") {
        val repoUrl = "https://github.com/${BuildConfig.GITHUB_REPO}"
        val releasesUrl = "$repoUrl/releases"
        val issuesUrl = "$repoUrl/issues"

        item(key = "about_header", contentType = "card_about_header") {
            Column(
                modifier = cardMod,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_app_logo_full),
                    contentDescription = "Rust Music",
                    modifier = Modifier.size(68.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Rust Music",
                        color = YtTextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(YtRed.copy(alpha = 0.22f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            color = YtRed,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = "Cliente nativo de YouTube Music para Android con núcleo en Rust e interfaz Jetpack Compose",
                    color = YtTextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Text(
                    text = "Paquete: com.rustmusic.app • Build ${BuildConfig.VERSION_CODE}",
                    color = YtTextSecondary.copy(alpha = 0.7f),
                    fontSize = 11.sp
                )
            }
        }

        item(key = "about_updater", contentType = "card_about_updater") {
            val pending = pendingUpdateInfo
            val lastCheckLabel = remember(settings.lastUpdateCheckMs) {
                if (settings.lastUpdateCheckMs <= 0L) "Pendiente"
                else {
                    val sdf = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                    sdf.format(java.util.Date(settings.lastUpdateCheckMs))
                }
            }
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = YtRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Actualizaciones automáticas",
                        color = YtTextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = "Busca nuevas versiones automáticamente ${settings.updateCheckIntervalDescription()} y te avisa cuando haya una disponible.",
                    color = YtTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.5.sp
                )
                Text(
                    text = "Versión instalada: v${BuildConfig.VERSION_NAME} • Última verificación: $lastCheckLabel",
                    color = YtTextSecondary.copy(alpha = 0.85f),
                    fontSize = 11.5.sp
                )

                Text(
                    text = "Frecuencia automática",
                    color = YtTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UpdateCheckInterval.entries.forEach { interval ->
                        val isSelected = settings.updateCheckInterval == interval
                        val chipLabel = if (interval == UpdateCheckInterval.CUSTOM && isSelected) {
                            "Personalizado (${settings.customIntervalShortLabel()})"
                        } else {
                            interval.label
                        }
                        AdaptiveFilterChip(
                            selected = isSelected,
                            onClick = {
                                if (interval == UpdateCheckInterval.CUSTOM) {
                                    val h = settings.updateCheckCustomHours.coerceIn(12, 720)
                                    val useDays = h >= 24 && h % 24 == 0
                                    customIntervalInDays = useDays
                                    customIntervalInput = (if (useDays) h / 24 else h).toString()
                                    showCustomUpdateIntervalDialog = true
                                } else {
                                    AppSettingsStore.update { it.copy(updateCheckInterval = interval) }
                                    onToast("Verificación automática: ${AppSettingsStore.current.updateCheckIntervalDescription()}")
                                }
                            },
                            label = chipLabel
                        )
                    }
                }

                OutlinedButton(
                    enabled = !checkingUpdate && !downloadingUpdate,
                    onClick = {
                        if (!NetworkMonitor.isOnline.value) {
                            manualCheckStatus = "Sin conexión a internet"
                            onToast("Sin conexión a internet")
                            return@OutlinedButton
                        }
                        checkingUpdate = true
                        manualCheckStatus = null
                        scope.launch {
                            val res = AppUpdater.checkForUpdates(forceRefresh = true)
                            checkingUpdate = false
                            when (res) {
                                is UpdateCheckResult.UpdateAvailable -> {
                                    if (AppSettingsStore.current.updateSnoozedTag == res.info.tagName) {
                                        AppSettingsStore.update {
                                            it.copy(updateSnoozedTag = "", updateSnoozedUntilMs = 0L)
                                        }
                                    }
                                    manualCheckStatus = null
                                    onToast("Nueva versión disponible: ${res.info.tagName}")
                                }
                                is UpdateCheckResult.UpToDate -> {
                                    manualCheckStatus = "✓ Estás en la última versión (v${res.currentVersion})"
                                    onToast("Tu aplicación ya está al día")
                                }
                                is UpdateCheckResult.Error -> {
                                    manualCheckStatus = "Error: ${res.message}"
                                    onToast(res.message)
                                }
                            }
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (checkingUpdate) {
                        CircularProgressIndicator(
                            color = YtRed,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Buscando actualizaciones…", color = YtTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = YtTextPrimary, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Buscar actualizaciones ahora", color = YtTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (pending != null) {
                    HorizontalDivider(color = YtDivider)
                    Text(
                        text = "Nueva versión disponible: ${pending.tagName}",
                        color = YtTextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (pending.releaseNotes.isNotBlank()) {
                        val parsedBlocks = remember(pending.releaseNotes) {
                            AppUpdater.parseLocalizedReleaseNotes(pending.releaseNotes)
                        }
                        if (parsedBlocks.isNotEmpty()) {
                            FormattedReleaseNotes(blocks = parsedBlocks, maxBullets = 5)
                        }
                    }
                    if (downloadingUpdate) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (downloadProgress >= 0f) {
                                LinearProgressIndicator(
                                    progress = { downloadProgress },
                                    color = YtRed,
                                    trackColor = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier.fillMaxWidth().clip(CircleShape)
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = YtRed,
                                    trackColor = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier.fillMaxWidth().clip(CircleShape)
                                )
                            }
                            if (downloadDetail.isNotBlank()) {
                                Text(downloadDetail, color = YtTextSecondary, fontSize = 11.sp)
                            }
                        }
                    } else if (downloadedApkFile != null && downloadedApkFile!!.exists()) {
                        Button(
                            onClick = {
                                val file = downloadedApkFile!!
                                if (!AppUpdater.canInstallPackages(context)) {
                                    onToast("Activa «Permitir desde esta fuente» y vuelve para instalar")
                                    AppUpdater.openUnknownSourcesSettings(context)
                                } else {
                                    runCatching { AppUpdater.launchApkInstaller(context, file) }
                                        .onFailure { onToast("No se pudo abrir el instalador: ${it.message}") }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = chipSelectedLabel),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Instalar APK descargado", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (pending.apkDownloadUrl.isNullOrBlank()) {
                                    openExternalUrl(pending.htmlUrl)
                                    return@Button
                                }
                                downloadingUpdate = true
                                downloadProgress = 0f
                                downloadDetail = "Iniciando descarga…"
                                scope.launch {
                                    val dl = AppUpdater.downloadApk(context, pending) { frac, got, total ->
                                        downloadProgress = frac
                                        val gotMb = String.format(Locale.US, "%.1f", got / (1024f * 1024f))
                                        downloadDetail = if (total > 0L) {
                                            val totalMb = String.format(Locale.US, "%.1f", total / (1024f * 1024f))
                                            val pct = (frac * 100f).roundToInt().coerceIn(0, 100)
                                            "Descargando: $gotMb MB / $totalMb MB ($pct%)"
                                        } else {
                                            "Descargando: $gotMb MB…"
                                        }
                                    }
                                    downloadingUpdate = false
                                    dl.onSuccess { file ->
                                        downloadedApkFile = file
                                        if (!AppUpdater.canInstallPackages(context)) {
                                            onToast("Activa «Permitir desde esta fuente» y vuelve para instalar")
                                            AppUpdater.openUnknownSourcesSettings(context)
                                        } else {
                                            runCatching { AppUpdater.launchApkInstaller(context, file) }
                                                .onFailure { onToast("No se pudo abrir el instalador: ${it.message}") }
                                        }
                                    }.onFailure { err ->
                                        onToast(err.message ?: "Error al descargar la actualización")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = chipSelectedLabel),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (pending.apkDownloadUrl != null) "Descargar ${pending.tagName}" else "Ver en GitHub",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else if (manualCheckStatus != null) {
                    val isOk = manualCheckStatus!!.startsWith("✓")
                    Text(
                        text = manualCheckStatus!!,
                        color = if (isOk) {
                            if (isMatYou) LocalCoverPalette.current?.primaryAccent ?: Color(0xFF69F0AE) else Color(0xFF69F0AE)
                        } else {
                            Color(0xFFFF8A80)
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                } else {
                    Text(
                        text = "✓ Tu aplicación está al día.",
                        color = if (isMatYou) LocalCoverPalette.current?.primaryAccent ?: Color(0xFF69F0AE) else Color(0xFF69F0AE),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        item(key = "about_github", contentType = "card_about_github") {
            val changelogFileName = if (Locale.getDefault().language.startsWith("es", ignoreCase = true)) {
                "CHANGELOG.es.md"
            } else {
                "CHANGELOG.md"
            }
            val fullChangelogUrl = "$repoUrl/blob/main/$changelogFileName"
            val currentTag = "v${BuildConfig.VERSION_NAME}"
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Comunidad y GitHub",
                    color = YtTextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                AboutLinkRow(
                    icon = Icons.Filled.NewReleases,
                    iconTint = Color(0xFF80CBC4),
                    title = "Novedades de esta versión ($currentTag)",
                    subtitle = "Ver notas de lanzamiento dentro de la app",
                    showExternalIcon = false,
                    onClick = {
                        showVersionChangelog = true
                        if (versionChangelogBlocks.isEmpty()) {
                            loadingVersionChangelog = true
                            scope.launch {
                                val (blocks, isRemote) = AppUpdater.fetchReleaseNotesForTag(currentTag)
                                versionChangelogBlocks = blocks
                                versionChangelogIsRemote = isRemote
                                loadingVersionChangelog = false
                            }
                        }
                    }
                )
                HorizontalDivider(color = YtDivider)
                AboutLinkRow(
                    icon = Icons.Filled.Description,
                    iconTint = Color(0xFFCE93D8),
                    title = "Ver changelog completo en GitHub",
                    subtitle = changelogFileName,
                    onClick = { openExternalUrl(fullChangelogUrl) }
                )
                HorizontalDivider(color = YtDivider)
                AboutLinkRow(
                    icon = Icons.Filled.Star,
                    iconTint = Color(0xFFFFD54F),
                    title = "Deja una estrella en GitHub",
                    subtitle = BuildConfig.GITHUB_REPO,
                    onClick = { openExternalUrl(repoUrl) }
                )
                HorizontalDivider(color = YtDivider)
                AboutLinkRow(
                    icon = Icons.Filled.SystemUpdate,
                    iconTint = Color(0xFF90CAF9),
                    title = "Ver lanzamientos (Releases)",
                    subtitle = "Historial de versiones y descargas APK",
                    onClick = { openExternalUrl(releasesUrl) }
                )
                HorizontalDivider(color = YtDivider)
                AboutLinkRow(
                    icon = Icons.Filled.BugReport,
                    iconTint = Color(0xFFFF8A80),
                    title = "Reportar un error o sugerencia",
                    subtitle = "Abre un issue en GitHub",
                    onClick = { openExternalUrl(issuesUrl) }
                )
            }
        }

        item(key = "about_credits", contentType = "card_about_credits") {
            Column(modifier = cardMod, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Code,
                        contentDescription = null,
                        tint = YtRed,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Créditos y tecnologías",
                        color = YtTextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                CreditEntry(
                    title = BuildConfig.APP_AUTHOR,
                    detail = "Autor y mantenedor de Rust Music"
                )
                HorizontalDivider(color = YtDivider)
                CreditEntry(
                    title = "Antigravity (Google DeepMind)",
                    detail = "Asistencia de ingeniería, diseño e implementación"
                )
                HorizontalDivider(color = YtDivider)
                CreditEntry(
                    title = "Núcleo en Rust",
                    detail = "ytmusic_core • UniFFI 0.28 • Tokio • Reqwest (rustls) • Rusqlite (SQLite)"
                )
                CreditEntry(
                    title = "App Android",
                    detail = "Kotlin • Jetpack Compose • Material 3 Expressive • Navigation Compose"
                )
                CreditEntry(
                    title = "Audio e interfaz",
                    detail = "Media3 / ExoPlayer • Haze (Liquid Glass) • Coil • OkHttp"
                )
                HorizontalDivider(color = YtDivider)
                CreditEntry(
                    title = "Fuentes públicas de letras",
                    detail = "PaxSenix (Apple Music) • LRC.red / BetterLyrics • LRCLIB • KuGou • NetEase 163 • YouTube Music"
                )
            }
        }
        } // end about group
                }
            }
        }
    }

    if (showPreferredMenu) {
        AdaptiveInTreeDialog(
            onDismissRequest = { showPreferredMenu = false },
            title = "Fuente preferida de letras",
            dismissButton = {
                TextButton(onClick = { showPreferredMenu = false }) {
                    Text("Cerrar", color = YtTextSecondary)
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (settings.preferredLyricsProvider == null) YtRed.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable {
                            AppSettingsStore.update { it.copy(preferredLyricsProvider = null) }
                            showPreferredMenu = false
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Automático (por prioridad)",
                        color = if (settings.preferredLyricsProvider == null) YtRed else YtTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                ALL_LYRICS_PROVIDERS.forEach { prov ->
                    val selected = settings.preferredLyricsProvider == prov.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) YtRed.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable {
                                AppSettingsStore.update { it.copy(preferredLyricsProvider = prov.id) }
                                showPreferredMenu = false
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            prov.displayName,
                            color = if (selected) YtRed else YtTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    if (showCustomLimitDialog) {
        val parsedVal = customLimitInput.trim().toIntOrNull()
        val isValid = parsedVal != null && parsedVal >= 50
        AdaptiveInTreeDialog(
            onDismissRequest = { showCustomLimitDialog = false },
            title = "Límite personalizado",
            confirmButton = {
                Button(
                    enabled = isValid,
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = chipSelectedLabel),
                    shape = CircleShape,
                    onClick = {
                        val safeLimit = (parsedVal ?: 50).coerceAtLeast(50)
                        AppSettingsStore.update { s -> s.copy(autoDownloadLimit = safeLimit) }
                        if (settings.autoDownloadEnabled) {
                            TrackDownloadManager.syncAutoDownloadsIfNeeded()
                        }
                        showCustomLimitDialog = false
                        onToast("Límite actualizado a $safeLimit canciones")
                    }
                ) { Text("Aplicar", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomLimitDialog = false }) {
                    Text("Cancelar", color = YtTextSecondary)
                }
            }
        ) {
            Text(
                "Introduce la cantidad de canciones para la playlist local automática (mínimo 50).",
                color = YtTextSecondary,
                fontSize = 13.sp
            )
            OutlinedTextField(
                value = customLimitInput,
                onValueChange = { next ->
                    customLimitInput = next.filter { it.isDigit() }.take(4)
                },
                label = { Text("Cantidad (≥ 50)") },
                singleLine = true,
                isError = customLimitInput.isNotEmpty() && !isValid,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showRegenDialog) {
        AdaptiveInTreeDialog(
            onDismissRequest = { showRegenDialog = false },
            title = "Borrar y generar lista nueva",
            dismissButton = {
                TextButton(onClick = { showRegenDialog = false }) {
                    Text("Cancelar", color = YtTextSecondary)
                }
            }
        ) {
            Text(
                "Actualmente tienes ${dlStats.autoCount} canciones automáticas y ${dlStats.manualCount} descargas propias. ¿Quieres conservar tus descargas propias?",
                color = YtTextSecondary,
                fontSize = 13.5.sp
            )
            Button(
                onClick = {
                    showRegenDialog = false
                    scope.launch {
                        val removed = TrackDownloadManager.regenerateAutoPlaylist(includeManual = false)
                        onToast("Renovada: $removed auto borradas (propias conservadas)")
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = chipSelectedLabel),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Sin afectar mis descargas propias", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = {
                    showRegenDialog = false
                    scope.launch {
                        val removed = TrackDownloadManager.regenerateAutoPlaylist(includeManual = true)
                        onToast("Lista borrada ($removed canciones) y generando nueva")
                    }
                },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Borrar toda la lista (incluir propias)", color = Color(0xFFFF6E6E), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }

    if (showCustomUpdateIntervalDialog) {
        val minVal = if (customIntervalInDays) 1 else 12
        val maxVal = if (customIntervalInDays) 30 else 720
        val parsedVal = customIntervalInput.trim().toIntOrNull()
        val isValid = parsedVal != null && parsedVal in minVal..maxVal
        AdaptiveInTreeDialog(
            onDismissRequest = { showCustomUpdateIntervalDialog = false },
            title = "Intervalo personalizado",
            confirmButton = {
                Button(
                    enabled = isValid,
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = chipSelectedLabel),
                    shape = CircleShape,
                    onClick = {
                        val safeVal = (parsedVal ?: minVal).coerceIn(minVal, maxVal)
                        val hours = (if (customIntervalInDays) safeVal * 24 else safeVal).coerceIn(12, 720)
                        AppSettingsStore.update {
                            it.copy(
                                updateCheckInterval = UpdateCheckInterval.CUSTOM,
                                updateCheckCustomHours = hours
                            )
                        }
                        showCustomUpdateIntervalDialog = false
                        onToast("Intervalo actualizado: ${AppSettingsStore.current.updateCheckIntervalDescription()}")
                    }
                ) { Text("Aplicar", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomUpdateIntervalDialog = false }) {
                    Text("Cancelar", color = YtTextSecondary)
                }
            }
        ) {
            Text(
                "Elige cada cuánto buscar nuevas versiones (mínimo 12 horas, máximo 30 días).",
                color = YtTextSecondary,
                fontSize = 13.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdaptiveFilterChip(
                    selected = !customIntervalInDays,
                    onClick = {
                        if (customIntervalInDays) {
                            customIntervalInDays = false
                            val cur = customIntervalInput.toIntOrNull()
                            if (cur != null) customIntervalInput = (cur * 24).coerceIn(12, 720).toString()
                        }
                    },
                    label = "Horas"
                )
                AdaptiveFilterChip(
                    selected = customIntervalInDays,
                    onClick = {
                        if (!customIntervalInDays) {
                            customIntervalInDays = true
                            val cur = customIntervalInput.toIntOrNull()
                            if (cur != null) customIntervalInput = ((cur + 23) / 24).coerceIn(1, 30).toString()
                        }
                    },
                    label = "Días"
                )
            }
            OutlinedTextField(
                value = customIntervalInput,
                onValueChange = { next ->
                    customIntervalInput = next.filter { it.isDigit() }.take(3)
                },
                label = {
                    Text(if (customIntervalInDays) "Cantidad (1 a 30 días)" else "Cantidad (12 a 720 horas)")
                },
                singleLine = true,
                isError = customIntervalInput.isNotEmpty() && !isValid,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showVersionChangelog) {
        val currentTag = "v${BuildConfig.VERSION_NAME}"
        val tagReleaseUrl = "https://github.com/${BuildConfig.GITHUB_REPO}/releases/tag/$currentTag"
        AdaptiveInTreeDialog(
            onDismissRequest = { showVersionChangelog = false },
            leadingHeader = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NewReleases,
                        contentDescription = null,
                        tint = Color(0xFF80CBC4),
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Novedades de $currentTag",
                            color = YtTextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Rust Music • Build ${BuildConfig.VERSION_CODE}",
                            color = YtTextSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { openExternalUrl(tagReleaseUrl) }) {
                    Text("Ver en GitHub", color = YtTextSecondary, fontSize = 12.5.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = { showVersionChangelog = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = YtRed,
                        contentColor = chipSelectedLabel
                    ),
                    shape = CircleShape
                ) {
                    Text("Cerrar", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        ) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 380.dp)
            ) {
                if (loadingVersionChangelog) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = YtRed,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Cargando notas de $currentTag…",
                            color = YtTextSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (versionChangelogBlocks.isNotEmpty()) {
                            FormattedReleaseNotes(blocks = versionChangelogBlocks)
                        } else {
                            Text(
                                text = "No hay notas disponibles para esta versión.",
                                color = YtTextSecondary,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                        }
                        if (!versionChangelogIsRemote) {
                            Text(
                                text = "Mostrando notas integradas sin conexión.",
                                color = YtTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutLinkRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    showExternalIcon: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = YtTextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = YtTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(
            imageVector = if (showExternalIcon) Icons.AutoMirrored.Filled.OpenInNew else Icons.Filled.ChevronRight,
            contentDescription = "Abrir",
            tint = YtTextSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun CreditEntry(
    title: String,
    detail: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(title, color = YtTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(detail, color = YtTextSecondary, fontSize = 11.5.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun SliderBlock(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    subtitle: String? = null,
    defaultValue: Float? = null,
    onReset: (() -> Unit)? = null
) {
    val settings = com.ytmusic.rust.ui.theme.LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    val glass = settings.liquidGlassEnabled
    val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = YtTextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(valueText, color = YtTextSecondary, fontSize = 12.sp)
            if (defaultValue != null && onReset != null) {
                val threshold = (span * 0.008f).coerceAtLeast(0.005f)
                val isModified = abs(value - defaultValue) > threshold
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(enabled = isModified, onClick = onReset),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Replay,
                        contentDescription = "Restablecer predeterminado",
                        tint = if (isModified) YtRed else YtTextSecondary.copy(alpha = 0.35f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
        if (subtitle != null) {
            Text(subtitle, color = YtTextSecondary, fontSize = 11.sp)
        }
        Spacer(Modifier.height(4.dp))
        LiquidGlassSlider(
            value = norm,
            onValueChange = { f ->
                onValueChange(valueRange.start + f.coerceIn(0f, 1f) * span)
            },
            glassEnabled = glass,
            transparency = settings.liquidGlassTransparency,
            accentColor = if (isMatYou) coverPalette!!.primaryAccent else YtRed,
            expressiveM3 = isMatYou,
            inactiveTrackColor = if (isMatYou) coverPalette!!.primaryContainer.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.20f)
        )
    }
}

private fun miniPlayerButtonIcon(btn: MiniPlayerButton): ImageVector = when (btn) {
    MiniPlayerButton.PREVIOUS -> Icons.Filled.SkipPrevious
    MiniPlayerButton.LIKE -> Icons.Filled.FavoriteBorder
    MiniPlayerButton.PLAY_PAUSE -> Icons.Filled.PlayArrow
    MiniPlayerButton.NEXT -> Icons.Filled.SkipNext
    MiniPlayerButton.LYRICS -> Icons.Filled.Lyrics
    MiniPlayerButton.QUEUE -> Icons.AutoMirrored.Filled.QueueMusic
}

@Composable
private fun SettingsGroupCard(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    summary: String,
    glass: Boolean,
    settings: PlayerSettings,
    avatarUrl: String? = null,
    onClick: () -> Unit
) {
    val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                enabled = glass,
                shape = RoundedCornerShape(if (isMatYou) 28.dp else 18.dp),
                hazeState = null,
                blurDp = settings.liquidGlassBlurDp,
                transparency = settings.liquidGlassTransparency,
                elevated = false,
                fallbackColor = YtSurface
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .border(1.dp, iconBg.copy(alpha = 0.45f), CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(if (isMatYou) CircleShape else RoundedCornerShape(11.dp))
                    .background(iconBg.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconBg, modifier = Modifier.size(21.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = YtTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = summary,
                color = YtTextSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = "Abrir",
            tint = YtTextSecondary
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val settings = com.ytmusic.rust.ui.theme.LocalPlayerSettings.current
    val thumbOn = if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
        LocalCoverPalette.current?.onPrimary ?: Color(0xFF101218)
    } else {
        Color.White
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = YtTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = YtTextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = YtRed,
                checkedThumbColor = thumbOn
            )
        )
    }
}
