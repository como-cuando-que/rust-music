package com.ytmusic.rust.ui

import android.net.Uri
import android.os.SystemClock
import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ytmusic.rust.BuildConfig
import com.ytmusic.rust.data.AppScreenCache
import com.ytmusic.rust.data.AppSettingsStore
import com.ytmusic.rust.data.AppUpdater
import com.ytmusic.rust.data.DevicePerformance
import com.ytmusic.rust.data.LocalPerformanceProfile
import com.ytmusic.rust.data.NetworkMonitor
import com.ytmusic.rust.data.ReleaseUpdateInfo
import com.ytmusic.rust.data.UpdateCheckResult
import com.ytmusic.rust.data.VisualStyle
import com.ytmusic.rust.playback.PlaybackController
import com.ytmusic.rust.playback.TrackDownloadManager
import com.ytmusic.rust.ui.components.AdaptiveInTreeDialog
import com.ytmusic.rust.ui.components.AdaptiveTrackActionSheet
import com.ytmusic.rust.ui.components.AddToPlaylistDialog
import com.ytmusic.rust.ui.components.FormattedReleaseNotes
import com.ytmusic.rust.ui.components.LocalActiveHazeSource
import com.ytmusic.rust.ui.components.LocalMainHazeState
import com.ytmusic.rust.ui.components.LocalRootModalPortal
import com.ytmusic.rust.ui.components.LocalTrackActionSheetLauncher
import com.ytmusic.rust.ui.components.RootModalPortalState
import com.ytmusic.rust.ui.components.TrackActionSheetRequest
import com.ytmusic.rust.ui.components.liquidGlass
import com.ytmusic.rust.ui.components.liquidGlassSource
import com.ytmusic.rust.ui.theme.CoverColorPalette
import com.ytmusic.rust.ui.theme.LocalCoverPalette
import com.ytmusic.rust.ui.theme.YtMusicTheme
import com.ytmusic.rust.ui.theme.extractCoverPalette
import dev.chrisbanes.haze.HazeState
import com.ytmusic.rust.ui.screens.AccountDialog
import com.ytmusic.rust.ui.screens.AlbumDetailScreen
import com.ytmusic.rust.ui.screens.ArtistDetailScreen
import com.ytmusic.rust.ui.screens.FullPlayerScreen
import com.ytmusic.rust.ui.screens.GoogleLoginScreen
import com.ytmusic.rust.ui.screens.HomeScreen
import com.ytmusic.rust.ui.screens.LibraryScreen
import com.ytmusic.rust.ui.screens.MiniPlayer
import com.ytmusic.rust.ui.screens.PlayerInitialSheet
import com.ytmusic.rust.ui.screens.PlaylistDetailScreen
import com.ytmusic.rust.ui.screens.SearchScreen
import com.ytmusic.rust.ui.screens.SettingsScreen
import com.ytmusic.rust.ui.theme.YtBlack
import com.ytmusic.rust.ui.theme.YtNavBar
import com.ytmusic.rust.ui.theme.YtTextPrimary
import com.ytmusic.rust.ui.theme.YtTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import uniffi.ytmusic_core.AccountInfo
import uniffi.ytmusic_core.AnimatedArtwork
import uniffi.ytmusic_core.BrowseCard
import uniffi.ytmusic_core.LocalPlaylist
import uniffi.ytmusic_core.Track
import uniffi.ytmusic_core.YtMusicEngine

private object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val LOGIN = "login"
    const val ALBUM = "album/{browseId}"
    const val ARTIST = "artist/{browseId}"
    const val PLAYLIST = "playlist/{browseId}"
    const val LOCAL_PLAYLIST = "local_playlist/{id}"

    fun album(browseId: String) = "album/${Uri.encode(browseId)}"
    fun artist(browseId: String) = "artist/${Uri.encode(browseId)}"
    fun playlist(browseId: String) = "playlist/${Uri.encode(browseId)}"
    fun localPlaylist(id: Long) = "local_playlist/$id"
}

@Composable
fun YtMusicRoot(
    engine: YtMusicEngine,
    controller: PlaybackController
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val topLevelRoutes = remember { setOf(Routes.HOME, Routes.SEARCH, Routes.LIBRARY, Routes.SETTINGS) }
    val activeTopLevelTab = remember(backStack) {
        val entries = navController.currentBackStack.value
        entries.asReversed()
            .firstOrNull { it.destination.route in topLevelRoutes }
            ?.destination
            ?.route
            ?: Routes.HOME
    }
    val playbackState by controller.state.collectAsState()
    val historyVersion by controller.historyVersion.collectAsState()
    val settings by AppSettingsStore.state.collectAsState()
    val isOnline by NetworkMonitor.isOnline.collectAsState()
    val downloadsMap by TrackDownloadManager.downloads.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val textToolbar = LocalTextToolbar.current
    val scope = rememberCoroutineScope()

    fun dismissActiveInputFocus() {
        if (textToolbar.status == TextToolbarStatus.Shown) {
            runCatching { textToolbar.hide() }
        }
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    var playerExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(playerExpanded) {
        if (playerExpanded) {
            dismissActiveInputFocus()
        }
    }
    var pendingPlayerSheet by remember { mutableStateOf(PlayerInitialSheet.NONE) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var accountInfo by remember {
        mutableStateOf(
            runCatching { engine.getAccountInfo() }.getOrDefault(
                AccountInfo(signedIn = false, name = null, handle = null, avatarUrl = null)
            )
        )
    }
    var authVersion by remember { mutableIntStateOf(0) }
    var playlistDialogTrack by remember { mutableStateOf<Track?>(null) }
    var localPlaylists by remember { mutableStateOf<List<LocalPlaylist>>(emptyList()) }
    var remotePlaylists by remember { mutableStateOf<List<BrowseCard>>(emptyList()) }
    var libraryRefreshTrigger by remember { mutableIntStateOf(0) }
    var homeRetapTick by remember { mutableIntStateOf(0) }
    var libraryRetapTick by remember { mutableIntStateOf(0) }
    var searchRetapTick by remember { mutableIntStateOf(0) }
    var settingsRetapTick by remember { mutableIntStateOf(0) }
    var autoUpdateInfo by remember { mutableStateOf<ReleaseUpdateInfo?>(null) }
    var showPostUpdateWhatsNew by remember { mutableStateOf(false) }
    var dismissedUpdateTagThisSession by remember { mutableStateOf<String?>(null) }
    var lastDetailNavMs by remember { mutableLongStateOf(0L) }
    var perfRefreshTick by remember { mutableIntStateOf(0) }
    val perfProfile = remember(settings.performanceMode, perfRefreshTick) {
        DevicePerformance.resolveProfile(context, settings.performanceMode)
    }

    fun navigateDetailSafe(route: String) {
        val now = SystemClock.elapsedRealtime()
        val curEntry = navController.currentBackStackEntry
        if (curEntry != null && !curEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (now - lastDetailNavMs < 420L) return
        val curRoute = curEntry?.destination?.route
        val curArg = curEntry?.arguments?.getString("browseId")
        val curLocalId = curEntry?.arguments?.getLong("id", -1L)
        val currentResolved = when (curRoute) {
            Routes.ALBUM -> curArg?.let { Routes.album(Uri.decode(it)) }
            Routes.ARTIST -> curArg?.let { Routes.artist(Uri.decode(it)) }
            Routes.PLAYLIST -> curArg?.let { Routes.playlist(Uri.decode(it)) }
            Routes.LOCAL_PLAYLIST -> if (curLocalId != null && curLocalId >= 0L) Routes.localPlaylist(curLocalId) else null
            else -> curRoute
        }
        if (currentResolved == route) return
        lastDetailNavMs = now
        navController.navigate(route) { launchSingleTop = true }
    }

    fun popBackStackSafe() {
        val curEntry = navController.currentBackStackEntry
        if (curEntry != null && !curEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        navController.popBackStack()
    }
    var autoDownloading by remember { mutableStateOf(false) }
    var autoDownloadProgress by remember { mutableFloatStateOf(0f) }
    var autoDownloadDetail by remember { mutableStateOf("") }
    var autoDownloadedApk by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(autoUpdateInfo?.tagName) {
        autoDownloadedApk = null
    }
    var activeTrackSheet by remember { mutableStateOf<TrackActionSheetRequest?>(null) }
    var currentAnimatedArtwork by remember(playbackState.currentTrack?.videoId) { mutableStateOf<AnimatedArtwork?>(null) }

    val currentTrack = playbackState.currentTrack
    val localAnimatedCoverPath = remember(currentTrack?.videoId, downloadsMap) {
        currentTrack?.videoId?.let { TrackDownloadManager.getCompletedAnimatedCoverFile(it)?.absolutePath }
    }

    LaunchedEffect(
        currentTrack?.videoId,
        localAnimatedCoverPath,
        settings.animatedCoversEnabled,
        settings.animatedCoversWifiOnly,
        perfProfile.allowAnimatedCovers,
        isOnline
    ) {
        val tr = currentTrack
        if (tr == null || !settings.animatedCoversEnabled || !perfProfile.allowAnimatedCovers) {
            currentAnimatedArtwork = null
            return@LaunchedEffect
        }
        if (localAnimatedCoverPath != null) {
            return@LaunchedEffect
        }
        if (!isOnline || (settings.animatedCoversWifiOnly && !TrackDownloadManager.isWifiConnected(context))) {
            currentAnimatedArtwork = null
            return@LaunchedEffect
        }
        val reqVid = tr.videoId
        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                engine.getAnimatedArtwork(tr.title, tr.artistDisplay, tr.albumTitle)
            }.getOrNull()
        }
        if (reqVid == playbackState.currentTrack?.videoId) {
            currentAnimatedArtwork = fetched
        }
    }

    LaunchedEffect(authVersion) {
        val currentRefreshSnapshot = libraryRefreshTrigger
        val info = withContext(Dispatchers.IO) {
            runCatching { engine.getAccountInfo() }.getOrDefault(
                AccountInfo(signedIn = false, name = null, handle = null, avatarUrl = null)
            )
        }
        accountInfo = info

        // Stage 1: Immediately pre-warm AppScreenCache from local SQLite (<5ms)
        val (localLiked, localPls, localHist) = withContext(Dispatchers.IO) {
            val lLiked = runCatching { engine.getLikedTracks() }.getOrDefault(emptyList())
            val lPls = runCatching { engine.getLocalPlaylists() }.getOrDefault(emptyList())
            val lHist = runCatching { engine.getPlayHistory(100u) }.getOrDefault(emptyList())
            Triple(lLiked, lPls, lHist)
        }
        if (AppScreenCache.libraryLiked == null) {
            AppScreenCache.libraryLiked = localLiked
        }
        if (AppScreenCache.libraryLocalPlaylists == null) {
            AppScreenCache.libraryLocalPlaylists = localPls
        }
        if (AppScreenCache.libraryHistory == null) {
            AppScreenCache.libraryHistory = localHist
        }

        if (!info.signedIn) {
            AppScreenCache.libraryRemotePlaylists = emptyList()
            AppScreenCache.libraryLoadedAuthVersion = authVersion
            AppScreenCache.libraryLoadedRefreshVersion = currentRefreshSnapshot
            return@LaunchedEffect
        }

        // Stage 2: Pre-warm remote Google library in parallel at startup so Biblioteca opens in 0ms
        val (remLiked, remPls, remHist) = withContext(Dispatchers.IO) {
            coroutineScope {
                val dLiked = async { runCatching { engine.getRemoteLikedTracks() }.getOrNull() }
                val dPls = async { runCatching { engine.getRemotePlaylists() }.getOrNull() }
                val dHist = async { runCatching { engine.getRemoteHistory() }.getOrNull() }
                Triple(dLiked.await(), dPls.await(), dHist.await())
            }
        }
        val unliked = AppScreenCache.sessionUnlikedIds
        val syncedLocalLiked = withContext(Dispatchers.IO) {
            runCatching { engine.getLikedTracks() }.getOrDefault(localLiked)
        }
        AppScreenCache.libraryLiked = (syncedLocalLiked + remLiked.orEmpty())
            .filterNot { it.videoId in unliked }
            .distinctBy { it.videoId }
        if (remPls != null) {
            AppScreenCache.libraryRemotePlaylists = remPls
        }
        AppScreenCache.libraryHistory = (
            AppScreenCache.libraryHistory.orEmpty() + localHist + remHist.orEmpty()
            ).distinctBy { it.videoId }
        AppScreenCache.libraryLoadedAuthVersion = authVersion
        AppScreenCache.libraryLoadedRefreshVersion = libraryRefreshTrigger
        playbackState.currentTrack?.videoId?.let(controller::refreshLikeState)
    }

    LaunchedEffect(Unit) {
        TrackDownloadManager.init(context, engine)
        TrackDownloadManager.checkScheduledRegeneration()
        TrackDownloadManager.syncAutoDownloadsIfNeeded()
    }

    var wasOfflineForHooks by remember { mutableStateOf(!isOnline) }
    LaunchedEffect(isOnline) {
        if (!isOnline) {
            wasOfflineForHooks = true
            return@LaunchedEffect
        }
        if (wasOfflineForHooks) {
            wasOfflineForHooks = false
            TrackDownloadManager.onNetworkRestored()
        }
        if (accountInfo.signedIn) {
            val refreshed = withContext(Dispatchers.IO) {
                runCatching { engine.refreshAccountInfo() }.getOrNull()
            }
            if (refreshed != null && refreshed.signedIn) {
                accountInfo = refreshed
            }
        }
    }

    var updateCheckTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                NetworkMonitor.recheck()
                perfRefreshTick++
                updateCheckTick++
                TrackDownloadManager.checkScheduledRegeneration()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute == Routes.HOME) {
            NetworkMonitor.recheck()
        }
    }

    fun shouldPromptUpdate(info: ReleaseUpdateInfo): Boolean {
        if (dismissedUpdateTagThisSession == info.tagName) return false
        val cur = AppSettingsStore.current
        val isSnoozed = info.tagName == cur.updateSnoozedTag &&
            System.currentTimeMillis() < cur.updateSnoozedUntilMs
        return !isSnoozed
    }

    LaunchedEffect(Unit) {
        val lastSeen = AppSettingsStore.current.lastSeenAppVersion
        if (lastSeen.isBlank() || AppUpdater.compareSemVer(BuildConfig.VERSION_NAME, lastSeen) > 0) {
            delay(650L)
            if (autoUpdateInfo == null) {
                showPostUpdateWhatsNew = true
            }
        }
    }

    LaunchedEffect(
        updateCheckTick,
        isOnline,
        settings.updateCheckInterval,
        settings.updateCheckCustomHours
    ) {
        if (autoUpdateInfo == null) {
            val cached = AppUpdater.pendingUpdate.value
            if (cached != null &&
                AppUpdater.compareSemVer(cached.tagName, BuildConfig.VERSION_NAME) > 0 &&
                shouldPromptUpdate(cached)
            ) {
                delay(900L)
                if (autoUpdateInfo == null && shouldPromptUpdate(cached)) {
                    autoUpdateInfo = cached
                }
            }
        }
        if (!isOnline) return@LaunchedEffect
        val s = AppSettingsStore.current
        val now = System.currentTimeMillis()
        val intervalMs = s.effectiveUpdateCheckIntervalMs
        val snoozeExpired = s.updateSnoozedTag.isNotBlank() && now >= s.updateSnoozedUntilMs
        val cacheMissing = s.cachedLatestReleaseJson.isBlank()
        val due = (now - s.lastUpdateCheckMs) >= intervalMs || snoozeExpired || cacheMissing
        if (!due) return@LaunchedEffect
        delay(1_800L)
        val res = AppUpdater.checkForUpdates(forceRefresh = snoozeExpired || cacheMissing)
        if (res is UpdateCheckResult.UpdateAvailable) {
            if (snoozeExpired && res.info.tagName == AppSettingsStore.current.updateSnoozedTag) {
                AppSettingsStore.update {
                    it.copy(updateSnoozedTag = "", updateSnoozedUntilMs = 0L)
                }
            }
            if (shouldPromptUpdate(res.info) && autoUpdateInfo == null) {
                autoUpdateInfo = res.info
            }
        }
    }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun downloadSingleTrack(track: Track) {
        scope.launch {
            val msg = TrackDownloadManager.downloadManual(track)
            libraryRefreshTrigger++
            toast(msg)
        }
    }

    fun downloadTrackBatch(tracks: List<Track>) {
        scope.launch {
            val msg = TrackDownloadManager.downloadManualBatch(tracks)
            libraryRefreshTrigger++
            toast(msg)
        }
    }

    fun removeDownloadedTrack(videoId: String) {
        scope.launch {
            TrackDownloadManager.removeDownload(videoId)
            libraryRefreshTrigger++
            toast("Descarga eliminada")
        }
    }

    fun openAddToPlaylist(track: Track) {
        dismissActiveInputFocus()
        scope.launch {
            withContext(Dispatchers.IO) {
                localPlaylists = runCatching { engine.getLocalPlaylists() }.getOrDefault(emptyList())
                remotePlaylists = if (accountInfo.signedIn) {
                    runCatching { engine.getRemotePlaylists() }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            playlistDialogTrack = track
        }
    }

    fun toggleLikeTrack(track: Track) {
        scope.launch {
            val liked = withContext(Dispatchers.IO) {
                runCatching { engine.toggleLike(track) }.getOrNull()
            }
            if (liked != null) {
                if (liked) {
                    AppScreenCache.sessionUnlikedIds.remove(track.videoId)
                    AppScreenCache.libraryLiked = listOf(track) +
                        AppScreenCache.libraryLiked.orEmpty().filterNot { it.videoId == track.videoId }
                } else {
                    AppScreenCache.sessionUnlikedIds.add(track.videoId)
                    AppScreenCache.libraryLiked = AppScreenCache.libraryLiked
                        ?.filterNot { it.videoId == track.videoId }
                }
                toast(if (liked) "Añadido a Me gusta" else "Quitado de Me gusta")
                if (playbackState.currentTrack?.videoId == track.videoId) {
                    controller.refreshLikeState(track.videoId)
                }
                libraryRefreshTrigger++
                AppScreenCache.libraryLoadedRefreshVersion = libraryRefreshTrigger
            }
        }
    }

    val mainHazeState = remember { HazeState() }
    val rootModalPortal = remember { RootModalPortalState() }
    var coverPalette by remember { mutableStateOf<CoverColorPalette?>(null) }
    LaunchedEffect(playbackState.currentTrack?.thumbnailUrl) {
        coverPalette = extractCoverPalette(context, playbackState.currentTrack?.thumbnailUrl)
    }

    CompositionLocalProvider(LocalPerformanceProfile provides perfProfile) {
    YtMusicTheme(settings = settings, coverPalette = coverPalette) {
    CompositionLocalProvider(
        LocalMainHazeState provides (if (settings.liquidGlassEnabled) mainHazeState else null),
        LocalRootModalPortal provides rootModalPortal,
        LocalTrackActionSheetLauncher provides { req -> dismissActiveInputFocus(); activeTrackSheet = req }
    ) {
    Box(modifier = Modifier.fillMaxSize().background(YtBlack)) {
        // Content layer scrolls cleanly edge-to-edge behind the floating glass MiniPlayer & NavBar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(
                    if (settings.liquidGlassEnabled) {
                        Modifier.liquidGlassSource(mainHazeState)
                    } else {
                        Modifier
                    }
                )
        ) {
            CompositionLocalProvider(
                LocalActiveHazeSource provides (if (settings.liquidGlassEnabled) mainHazeState else null)
            ) {
            val tabOrder = remember {
                mapOf(
                    Routes.HOME to 0,
                    Routes.SEARCH to 1,
                    Routes.LIBRARY to 2,
                    Routes.SETTINGS to 3
                )
            }
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.fillMaxSize(),
                enterTransition = {
                    val dur = if (perfProfile.disableAnimations) 0 else AppSettingsStore.current.tabTransitionMs.coerceIn(0, 600)
                    if (dur == 0) return@NavHost EnterTransition.None
                    val fromIdx = tabOrder[initialState.destination.route]
                    val toIdx = tabOrder[targetState.destination.route]
                    if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                        val dir = if (toIdx > fromIdx) 1 else -1
                        fadeIn(tween(dur, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(dur, easing = FastOutSlowInEasing)) { dir * (it / 16) }
                    } else {
                        fadeIn(tween(dur, easing = FastOutSlowInEasing))
                    }
                },
                exitTransition = {
                    val dur = if (perfProfile.disableAnimations) 0 else AppSettingsStore.current.tabTransitionMs.coerceIn(0, 600)
                    if (dur == 0) return@NavHost ExitTransition.None
                    val fromIdx = tabOrder[initialState.destination.route]
                    val toIdx = tabOrder[targetState.destination.route]
                    val fadeDur = (dur * 0.85f).toInt().coerceAtLeast(1)
                    if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                        val dir = if (toIdx > fromIdx) 1 else -1
                        fadeOut(tween(fadeDur, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(dur, easing = FastOutSlowInEasing)) { -dir * (it / 16) }
                    } else {
                        fadeOut(tween(fadeDur, easing = FastOutSlowInEasing))
                    }
                },
                popEnterTransition = {
                    val dur = if (perfProfile.disableAnimations) 0 else AppSettingsStore.current.tabTransitionMs.coerceIn(0, 600)
                    if (dur == 0) return@NavHost EnterTransition.None
                    val fromIdx = tabOrder[initialState.destination.route]
                    val toIdx = tabOrder[targetState.destination.route]
                    if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                        val dir = if (toIdx > fromIdx) 1 else -1
                        fadeIn(tween(dur, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(dur, easing = FastOutSlowInEasing)) { dir * (it / 16) }
                    } else {
                        fadeIn(tween(dur, easing = FastOutSlowInEasing))
                    }
                },
                popExitTransition = {
                    val dur = if (perfProfile.disableAnimations) 0 else AppSettingsStore.current.tabTransitionMs.coerceIn(0, 600)
                    if (dur == 0) return@NavHost ExitTransition.None
                    val fromIdx = tabOrder[initialState.destination.route]
                    val toIdx = tabOrder[targetState.destination.route]
                    val fadeDur = (dur * 0.85f).toInt().coerceAtLeast(1)
                    if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                        val dir = if (toIdx > fromIdx) 1 else -1
                        fadeOut(tween(fadeDur, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(dur, easing = FastOutSlowInEasing)) { -dir * (it / 16) }
                    } else {
                        fadeOut(tween(fadeDur, easing = FastOutSlowInEasing))
                    }
                }
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        engine = engine,
                        settings = settings,
                        accountInfo = accountInfo,
                        authVersion = authVersion,
                        currentVideoId = playbackState.currentTrack?.videoId,
                        isOnline = isOnline,
                        retapTick = homeRetapTick,
                        onOpenAccount = { dismissActiveInputFocus(); showAccountDialog = true },
                        onPlayTrack = { controller.playTrack(it, autoRadio = true) },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onOpenDownloadsPlaylist = {
                            scope.launch {
                                val dlId = withContext(Dispatchers.IO) {
                                    runCatching { engine.ensureDownloadsPlaylist().id }.getOrNull()
                                }
                                if (dlId != null) {
                                    navigateDetailSafe(Routes.localPlaylist(dlId))
                                }
                            }
                        },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = {
                            val added = controller.addToQueue(it)
                            toast(if (added) "Añadido a la cola" else "Ya está en la cola")
                        },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onDownloadTrack = ::downloadSingleTrack,
                        onRemoveDownload = ::removeDownloadedTrack,
                        onOpenAlbum = { navigateDetailSafe(Routes.album(it)) },
                        onOpenArtist = { navigateDetailSafe(Routes.artist(it)) },
                        onOpenPlaylist = { navigateDetailSafe(Routes.playlist(it)) }
                    )
                }
                composable(Routes.LOGIN) {
                    GoogleLoginScreen(
                        engine = engine,
                        onBack = { popBackStackSafe() },
                        onSignedIn = { info ->
                            AppScreenCache.clearAuthCaches()
                            accountInfo = info
                            authVersion++
                            libraryRefreshTrigger++
                            toast("Sesión iniciada: ${info.name ?: "Google"}")
                            popBackStackSafe()
                        }
                    )
                }
                composable(Routes.SEARCH) {
                    SearchScreen(
                        engine = engine,
                        accountInfo = accountInfo,
                        authVersion = authVersion,
                        dynamicPlaceholderEnabled = settings.dynamicSearchPlaceholder,
                        currentVideoId = playbackState.currentTrack?.videoId,
                        retapTick = searchRetapTick,
                        onPlayTrack = { controller.playTrack(it, autoRadio = true) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = {
                            val added = controller.addToQueue(it)
                            toast(if (added) "Añadido a la cola" else "Ya está en la cola")
                        },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onDownloadTrack = ::downloadSingleTrack,
                        onRemoveDownload = ::removeDownloadedTrack,
                        onOpenAlbum = { navigateDetailSafe(Routes.album(it)) },
                        onOpenArtist = { navigateDetailSafe(Routes.artist(it)) },
                        onOpenPlaylist = { navigateDetailSafe(Routes.playlist(it)) }
                    )
                }
                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        engine = engine,
                        accountInfo = accountInfo,
                        authVersion = authVersion,
                        currentVideoId = playbackState.currentTrack?.videoId,
                        refreshTrigger = libraryRefreshTrigger,
                        historyVersion = historyVersion,
                        retapTick = libraryRetapTick,
                        onOpenLogin = { navigateDetailSafe(Routes.LOGIN) },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = {
                            val added = controller.addToQueue(it)
                            toast(if (added) "Añadido a la cola" else "Ya está en la cola")
                        },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onDownloadTrack = ::downloadSingleTrack,
                        onRemoveDownload = ::removeDownloadedTrack,
                        onOpenLocalPlaylist = { navigateDetailSafe(Routes.localPlaylist(it)) },
                        onOpenRemotePlaylist = { navigateDetailSafe(Routes.playlist(it)) },
                        onOpenArtist = { navigateDetailSafe(Routes.artist(it)) },
                        onToast = ::toast
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        engine = engine,
                        settings = settings,
                        accountInfo = accountInfo,
                        currentArtworkUrl = playbackState.currentTrack?.thumbnailUrl,
                        retapTick = settingsRetapTick,
                        onOpenAccount = { dismissActiveInputFocus(); showAccountDialog = true },
                        onHistoryCleared = {
                            AppScreenCache.libraryHistory = emptyList()
                            libraryRefreshTrigger++
                        },
                        onToast = ::toast
                    )
                }
                composable(
                    route = Routes.ALBUM,
                    arguments = listOf(navArgument("browseId") { type = NavType.StringType })
                ) { entry ->
                    val bid = Uri.decode(entry.arguments?.getString("browseId").orEmpty())
                    AlbumDetailScreen(
                        engine = engine,
                        browseId = bid,
                        currentVideoId = playbackState.currentTrack?.videoId,
                        onBack = { popBackStackSafe() },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = {
                            val added = controller.addToQueue(it)
                            toast(if (added) "Añadido a la cola" else "Ya está en la cola")
                        },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onDownloadTrack = ::downloadSingleTrack,
                        onDownloadTracks = ::downloadTrackBatch,
                        onRemoveDownload = ::removeDownloadedTrack,
                        onOpenArtist = { navigateDetailSafe(Routes.artist(it)) }
                    )
                }
                composable(
                    route = Routes.ARTIST,
                    arguments = listOf(navArgument("browseId") { type = NavType.StringType })
                ) { entry ->
                    val bid = Uri.decode(entry.arguments?.getString("browseId").orEmpty())
                    ArtistDetailScreen(
                        engine = engine,
                        browseId = bid,
                        currentVideoId = playbackState.currentTrack?.videoId,
                        onBack = { popBackStackSafe() },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayTrack = { controller.playTrack(it, autoRadio = true) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = {
                            val added = controller.addToQueue(it)
                            toast(if (added) "Añadido a la cola" else "Ya está en la cola")
                        },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onDownloadTrack = ::downloadSingleTrack,
                        onRemoveDownload = ::removeDownloadedTrack,
                        onOpenAlbum = { navigateDetailSafe(Routes.album(it)) },
                        onOpenArtist = { navigateDetailSafe(Routes.artist(it)) },
                        onOpenPlaylist = { navigateDetailSafe(Routes.playlist(it)) }
                    )
                }
                composable(
                    route = Routes.PLAYLIST,
                    arguments = listOf(navArgument("browseId") { type = NavType.StringType })
                ) { entry ->
                    val bid = Uri.decode(entry.arguments?.getString("browseId").orEmpty())
                    PlaylistDetailScreen(
                        engine = engine,
                        browseId = bid,
                        localPlaylistId = null,
                        currentVideoId = playbackState.currentTrack?.videoId,
                        signedIn = accountInfo.signedIn,
                        onBack = { popBackStackSafe() },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = {
                            val added = controller.addToQueue(it)
                            toast(if (added) "Añadido a la cola" else "Ya está en la cola")
                        },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onDownloadTrack = ::downloadSingleTrack,
                        onDownloadTracks = ::downloadTrackBatch,
                        onRemoveDownload = ::removeDownloadedTrack,
                        onOpenArtist = { navigateDetailSafe(Routes.artist(it)) },
                        onToast = ::toast
                    )
                }
                composable(
                    route = Routes.LOCAL_PLAYLIST,
                    arguments = listOf(navArgument("id") { type = NavType.LongType })
                ) { entry ->
                    val id = entry.arguments?.getLong("id") ?: 0L
                    PlaylistDetailScreen(
                        engine = engine,
                        browseId = null,
                        localPlaylistId = id,
                        currentVideoId = playbackState.currentTrack?.videoId,
                        onBack = { popBackStackSafe() },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = {
                            val added = controller.addToQueue(it)
                            toast(if (added) "Añadido a la cola" else "Ya está en la cola")
                        },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onDownloadTrack = ::downloadSingleTrack,
                        onDownloadTracks = ::downloadTrackBatch,
                        onRemoveDownload = ::removeDownloadedTrack,
                        onOpenArtist = { navigateDetailSafe(Routes.artist(it)) },
                        onToast = ::toast
                    )
                }
            }
            }
        }

        // Floating Liquid Glass MiniPlayer + Custom Navigation Dock sampling mainHazeState live
        if (currentRoute != Routes.LOGIN) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(if (settings.visualStyle != VisualStyle.ORIGINAL) Color.Transparent else YtNavBar)
                    .navigationBarsPadding()
            ) {
                if (playbackState.currentTrack != null) {
                    val miniMotionSource = localAnimatedCoverPath
                        ?: currentAnimatedArtwork?.squareVideoUrl
                        ?: currentAnimatedArtwork?.tallVideoUrl
                    MiniPlayer(
                        state = playbackState,
                        positionFlow = controller.positionMs,
                        settings = settings,
                        hazeState = if (settings.liquidGlassEnabled) mainHazeState else null,
                        animatedMediaSource = miniMotionSource,
                        animatedCoverActive = !playerExpanded && playbackState.isPlaying && settings.animatedCoversEnabled && perfProfile.allowAnimatedCovers,
                        onClick = { dismissActiveInputFocus(); playerExpanded = true },
                        onTogglePlayPause = controller::togglePlayPause,
                        onSkipNext = controller::skipNext,
                        onSkipPrevious = controller::skipPrevious,
                        onToggleLike = {
                            controller.toggleLikeCurrent()
                            libraryRefreshTrigger++
                        },
                        onOpenLyrics = {
                            dismissActiveInputFocus()
                            pendingPlayerSheet = PlayerInitialSheet.LYRICS
                            playerExpanded = true
                        },
                        onOpenQueue = {
                            dismissActiveInputFocus()
                            pendingPlayerSheet = PlayerInitialSheet.QUEUE
                            playerExpanded = true
                        }
                    )
                }
                LiquidGlassNavBar(
                    currentRoute = activeTopLevelTab,
                    visualStyle = settings.visualStyle,
                    hazeState = if (settings.liquidGlassEnabled) mainHazeState else null,
                    blurDp = settings.liquidGlassBlurDp,
                    transparency = settings.liquidGlassTransparency,
                    onSelectRoute = { route ->
                        dismissActiveInputFocus()
                        if (route == activeTopLevelTab) {
                            if (currentRoute != route) {
                                navController.popBackStack(route, inclusive = false)
                            } else {
                                when (route) {
                                    Routes.HOME -> homeRetapTick++
                                    Routes.LIBRARY -> libraryRetapTick++
                                    Routes.SEARCH -> searchRetapTick++
                                    Routes.SETTINGS -> settingsRetapTick++
                                }
                            }
                        } else {
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        }

        // Fullscreen Player Overlay (pure slide avoids Haze RenderEffect alpha-flicker)
        AnimatedVisibility(
            visible = playerExpanded && playbackState.currentTrack != null,
            enter = if (perfProfile.disableAnimations) EnterTransition.None else slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it },
            exit = if (perfProfile.disableAnimations) ExitTransition.None else slideOutVertically(tween(230, easing = FastOutSlowInEasing)) { it }
        ) {
            FullPlayerScreen(
                engine = engine,
                state = playbackState,
                positionFlow = controller.positionMs,
                settings = settings,
                animatedArtwork = currentAnimatedArtwork,
                localAnimatedCoverPath = localAnimatedCoverPath,
                isVisible = playerExpanded,
                initialSheet = pendingPlayerSheet,
                onConsumeInitialSheet = { pendingPlayerSheet = PlayerInitialSheet.NONE },
                getCurrentPositionMs = controller::getCurrentPositionMs,
                onCollapse = {
                    pendingPlayerSheet = PlayerInitialSheet.NONE
                    playerExpanded = false
                },
                onTogglePlayPause = controller::togglePlayPause,
                onSkipNext = controller::skipNext,
                onSkipPrevious = controller::skipPrevious,
                onSeekTo = controller::seekTo,
                onToggleShuffle = controller::toggleShuffle,
                onCycleRepeat = controller::cycleRepeatMode,
                onToggleLike = {
                    controller.toggleLikeCurrent()
                    libraryRefreshTrigger++
                },
                onAddToPlaylist = ::openAddToPlaylist,
                onDownloadTrack = ::downloadSingleTrack,
                onRemoveDownload = ::removeDownloadedTrack,
                onSkipToQueueIndex = controller::skipToQueueIndex,
                onRemoveFromQueue = controller::removeFromQueue,
                onMoveQueueItem = controller::moveQueueItem,
                onMoveQueueItemToPlayNext = controller::moveTrackToPlayNext,
                onToggleLikeTrack = ::toggleLikeTrack,
                onSelectAudioOutput = controller::setPreferredAudioOutputDevice,
                onOpenAlbum = { navigateDetailSafe(Routes.album(it)) },
                onOpenArtist = { navigateDetailSafe(Routes.artist(it)) },
                onToast = ::toast
            )
        }

        if (showAccountDialog) {
            AccountDialog(
                account = accountInfo,
                onDismiss = { showAccountDialog = false },
                onSignInClick = {
                    showAccountDialog = false
                    navigateDetailSafe(Routes.LOGIN)
                },
                onSignOutClick = {
                    showAccountDialog = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            runCatching { engine.signOut() }
                        }
                        runCatching {
                            CookieManager.getInstance().removeAllCookies(null)
                            CookieManager.getInstance().flush()
                        }
                        AppScreenCache.clearAuthCaches()
                        accountInfo = AccountInfo(signedIn = false, name = null, handle = null, avatarUrl = null)
                        authVersion++
                        libraryRefreshTrigger++
                        toast("Sesión cerrada")
                    }
                }
            )
        }

        playlistDialogTrack?.let { tr ->
            AddToPlaylistDialog(
                track = tr,
                remotePlaylists = remotePlaylists,
                playlists = localPlaylists,
                onDismiss = { playlistDialogTrack = null },
                onSelectRemotePlaylist = { pid ->
                    playlistDialogTrack = null
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching { engine.addTrackToRemotePlaylist(pid, tr.videoId) }
                        }
                        libraryRefreshTrigger++
                        toast(if (res.isSuccess) "Añadido a tu playlist de Google" else "Error: ${res.exceptionOrNull()?.message}")
                    }
                },
                onSelectPlaylist = { pid ->
                    playlistDialogTrack = null
                    scope.launch {
                        withContext(Dispatchers.IO) { engine.addTrackToPlaylist(pid, tr) }
                        libraryRefreshTrigger++
                        toast("Añadido a la playlist")
                    }
                },
                onCreateAndAdd = { name ->
                    playlistDialogTrack = null
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (accountInfo.signedIn) {
                                val pid = runCatching { engine.createRemotePlaylist(name) }.getOrNull()
                                if (pid != null) {
                                    runCatching { engine.addTrackToRemotePlaylist(pid, tr.videoId) }
                                } else {
                                    val pl = engine.createPlaylist(name)
                                    engine.addTrackToPlaylist(pl.id, tr)
                                }
                            } else {
                                val pl = engine.createPlaylist(name)
                                engine.addTrackToPlaylist(pl.id, tr)
                            }
                        }
                        libraryRefreshTrigger++
                        toast("Playlist '$name' creada")
                    }
                }
            )
        }

        autoUpdateInfo?.let { info ->
            val onAccentText = if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
                LocalCoverPalette.current?.onPrimary ?: Color(0xFF101218)
            } else {
                Color.White
            }
            AdaptiveInTreeDialog(
                onDismissRequest = {
                    if (!autoDownloading) {
                        dismissedUpdateTagThisSession = info.tagName
                        autoUpdateInfo = null
                    }
                },
                title = "Nueva versión: ${info.tagName}",
                confirmButton = {
                    Button(
                        enabled = !autoDownloading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = com.ytmusic.rust.ui.theme.YtRed,
                            contentColor = onAccentText
                        ),
                        shape = CircleShape,
                        onClick = {
                            val cachedApk = autoDownloadedApk
                            if (cachedApk != null && cachedApk.exists()) {
                                if (!AppUpdater.canInstallPackages(context)) {
                                    toast("Activa «Permitir desde esta fuente» y vuelve para instalar")
                                    AppUpdater.openUnknownSourcesSettings(context)
                                } else {
                                    runCatching { AppUpdater.launchApkInstaller(context, cachedApk) }
                                        .onFailure { toast("No se pudo abrir el instalador") }
                                }
                                return@Button
                            }
                            if (info.apkDownloadUrl.isNullOrBlank()) {
                                autoUpdateInfo = null
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(info.htmlUrl))
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                                return@Button
                            }
                            autoDownloading = true
                            autoDownloadProgress = 0f
                            autoDownloadDetail = "Iniciando descarga…"
                            scope.launch {
                                val dl = AppUpdater.downloadApk(context, info) { frac, got, total ->
                                    autoDownloadProgress = frac
                                    val gotMb = String.format(Locale.US, "%.1f", got / (1024f * 1024f))
                                    autoDownloadDetail = if (total > 0L) {
                                        val totalMb = String.format(Locale.US, "%.1f", total / (1024f * 1024f))
                                        val pct = (frac * 100f).roundToInt().coerceIn(0, 100)
                                        "Descargando: $gotMb MB / $totalMb MB ($pct%)"
                                    } else {
                                        "Descargando: $gotMb MB…"
                                    }
                                }
                                autoDownloading = false
                                dl.onSuccess { file ->
                                    autoDownloadedApk = file
                                    if (!AppUpdater.canInstallPackages(context)) {
                                        toast("Activa «Permitir desde esta fuente» y vuelve para instalar")
                                        AppUpdater.openUnknownSourcesSettings(context)
                                    } else {
                                        runCatching { AppUpdater.launchApkInstaller(context, file) }
                                            .onFailure { toast("No se pudo abrir el instalador") }
                                    }
                                }.onFailure { err ->
                                    toast(err.message ?: "Error al descargar la actualización")
                                }
                            }
                        }
                    ) {
                        Text(
                            if (autoDownloadedApk != null && autoDownloadedApk!!.exists()) "Instalar APK"
                            else if (info.apkDownloadUrl != null) "Descargar"
                            else "Abrir",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !autoDownloading,
                        onClick = {
                            AppSettingsStore.update {
                                it.copy(
                                    updateSnoozedTag = info.tagName,
                                    updateSnoozedUntilMs = System.currentTimeMillis() + AppUpdater.REMIND_LATER_SNOOZE_MS
                                )
                            }
                            dismissedUpdateTagThisSession = info.tagName
                            autoUpdateInfo = null
                        }
                    ) {
                        Text("Recordar más tarde", color = YtTextPrimary, fontSize = 12.5.sp)
                    }
                }
            ) {
                if (info.releaseNotes.isNotBlank()) {
                    val parsedBlocks = remember(info.releaseNotes) {
                        AppUpdater.parseLocalizedReleaseNotes(info.releaseNotes)
                    }
                    if (parsedBlocks.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            FormattedReleaseNotes(blocks = parsedBlocks)
                        }
                    } else {
                        Text(
                            text = "Hay una actualización disponible para Rust Music en GitHub Releases.",
                            color = YtTextSecondary,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    Text(
                        text = "Hay una actualización disponible para Rust Music en GitHub Releases.",
                        color = YtTextSecondary,
                        fontSize = 13.sp
                    )
                }
                if (autoDownloading) {
                    if (autoDownloadProgress >= 0f) {
                        LinearProgressIndicator(
                            progress = { autoDownloadProgress },
                            color = com.ytmusic.rust.ui.theme.YtRed,
                            trackColor = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth().clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            color = com.ytmusic.rust.ui.theme.YtRed,
                            trackColor = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth().clip(CircleShape)
                        )
                    }
                    if (autoDownloadDetail.isNotBlank()) {
                        Text(autoDownloadDetail, color = YtTextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        // Short post-update "What's New" dialog (shown once on launch after upgrading, never on fresh install)
        if (showPostUpdateWhatsNew && autoUpdateInfo == null) {
            val onAccentText = if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
                LocalCoverPalette.current?.onPrimary ?: Color(0xFF101218)
            } else {
                Color.White
            }
            val summaryBlocks = remember { AppUpdater.currentVersionShortSummaryBlocks() }
            AdaptiveInTreeDialog(
                onDismissRequest = {
                    showPostUpdateWhatsNew = false
                    AppSettingsStore.update { it.copy(lastSeenAppVersion = BuildConfig.VERSION_NAME) }
                },
                title = "Qué hay de nuevo en v${BuildConfig.VERSION_NAME}",
                subtitle = "Resumen rápido de esta actualización",
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(
                            containerColor = com.ytmusic.rust.ui.theme.YtRed,
                            contentColor = onAccentText
                        ),
                        shape = CircleShape,
                        onClick = {
                            showPostUpdateWhatsNew = false
                            AppSettingsStore.update { it.copy(lastSeenAppVersion = BuildConfig.VERSION_NAME) }
                        }
                    ) {
                        Text("Entendido", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    FormattedReleaseNotes(blocks = summaryBlocks)
                }
                Text(
                    text = "Puedes ver el listado completo en Ajustes → Acerca de → Novedades de esta versión.",
                    color = YtTextSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        // Global In-Tree Track Action Sheet (3-dot menu for Home, Search, Library, Playlists, Albums, Artists)
        AdaptiveTrackActionSheet(
            request = activeTrackSheet,
            hazeState = if (settings.liquidGlassEnabled) mainHazeState else null,
            onDismiss = { activeTrackSheet = null }
        )

        // Root Modal Portal: renders dialogs declared inside NavHost OUTSIDE liquidGlassSource(mainHazeState)
        rootModalPortal.entries.forEach { (_, overlay) ->
            overlay()
        }
    }
    }
    }
    }
}

@Composable
private fun LiquidGlassNavBar(
    currentRoute: String?,
    visualStyle: VisualStyle,
    hazeState: HazeState?,
    blurDp: Float,
    transparency: Float,
    onSelectRoute: (String) -> Unit
) {
    val glassEnabled = visualStyle == VisualStyle.LIQUID_GLASS
    val isMaterialYou = visualStyle == VisualStyle.MATERIAL_YOU
    val coverPalette = LocalCoverPalette.current
    val items = remember {
        listOf(
            Triple(Routes.HOME, "Inicio", Icons.Filled.Home),
            Triple(Routes.SEARCH, "Buscar", Icons.Filled.Search),
            Triple(Routes.LIBRARY, "Biblioteca", Icons.Filled.LibraryMusic),
            Triple(Routes.SETTINGS, "Ajustes", Icons.Filled.Settings)
        )
    }

    val containerMod = when {
        glassEnabled -> Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .height(64.dp)
            .liquidGlass(
                enabled = true,
                shape = RoundedCornerShape(30.dp),
                hazeState = hazeState,
                blurDp = blurDp,
                transparency = transparency,
                elevated = true,
                borderWidth = 1.15.dp,
                fallbackColor = YtNavBar
            )
            .padding(horizontal = 6.dp, vertical = 5.dp)
        isMaterialYou -> Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .height(66.dp)
            .clip(CircleShape)
            .background(
                if (coverPalette != null) lerp(YtNavBar, coverPalette.surfaceTint, 0.45f)
                else YtNavBar
            )
            .border(
                width = 1.dp,
                color = (coverPalette?.primaryAccent ?: Color.White).copy(alpha = 0.18f),
                shape = CircleShape
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
        else -> Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(YtNavBar)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    }

    Row(
        modifier = containerMod,
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (route, label, icon) ->
            val selected = currentRoute == route
            val pillMod = when {
                selected && glassEnabled -> Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.34f), CircleShape)
                selected && isMaterialYou && coverPalette != null -> Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(coverPalette.primaryContainer)
                else -> Modifier
                    .weight(1f)
                    .clip(CircleShape)
            }
            val selectedTint = if (isMaterialYou && coverPalette != null) {
                coverPalette.primaryAccent
            } else {
                YtTextPrimary
            }
            Column(
                modifier = pillMod
                    .clickable { onSelectRoute(route) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) selectedTint else Color.White.copy(alpha = 0.62f),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    color = if (selected) selectedTint else Color.White.copy(alpha = 0.62f),
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
