package com.ytmusic.rust.ui

import android.net.Uri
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ytmusic.rust.data.AppScreenCache
import com.ytmusic.rust.data.AppSettingsStore
import com.ytmusic.rust.data.VisualStyle
import com.ytmusic.rust.playback.PlaybackController
import com.ytmusic.rust.ui.components.AddToPlaylistDialog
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.ytmusic_core.AccountInfo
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
    val playbackState by controller.state.collectAsState()
    val settings by AppSettingsStore.state.collectAsState()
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

    LaunchedEffect(authVersion) {
        accountInfo = withContext(Dispatchers.IO) {
            runCatching { engine.getAccountInfo() }.getOrDefault(
                AccountInfo(signedIn = false, name = null, handle = null, avatarUrl = null)
            )
        }
    }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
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
                toast(if (liked) "Añadido a Me gusta" else "Quitado de Me gusta")
                if (playbackState.currentTrack?.videoId == track.videoId) {
                    controller.refreshLikeState(track.videoId)
                }
                libraryRefreshTrigger++
            }
        }
    }

    val mainHazeState = remember { HazeState() }
    var coverPalette by remember { mutableStateOf<CoverColorPalette?>(null) }
    LaunchedEffect(playbackState.currentTrack?.thumbnailUrl) {
        coverPalette = extractCoverPalette(context, playbackState.currentTrack?.thumbnailUrl)
    }

    YtMusicTheme(settings = settings, coverPalette = coverPalette) {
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
                    val dur = AppSettingsStore.current.tabTransitionMs.coerceIn(0, 600)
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
                    val dur = AppSettingsStore.current.tabTransitionMs.coerceIn(0, 600)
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
                    val dur = AppSettingsStore.current.tabTransitionMs.coerceIn(0, 600)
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
                    val dur = AppSettingsStore.current.tabTransitionMs.coerceIn(0, 600)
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
                        retapTick = homeRetapTick,
                        onOpenAccount = { dismissActiveInputFocus(); showAccountDialog = true },
                        onPlayTrack = { controller.playTrack(it, autoRadio = true) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = { controller.addToQueue(it); toast("Añadido a la cola") },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onOpenAlbum = { navController.navigate(Routes.album(it)) },
                        onOpenArtist = { navController.navigate(Routes.artist(it)) },
                        onOpenPlaylist = { navController.navigate(Routes.playlist(it)) }
                    )
                }
                composable(Routes.LOGIN) {
                    GoogleLoginScreen(
                        engine = engine,
                        onBack = { navController.popBackStack() },
                        onSignedIn = { info ->
                            AppScreenCache.clearAuthCaches()
                            accountInfo = info
                            authVersion++
                            libraryRefreshTrigger++
                            toast("Sesión iniciada: ${info.name ?: "Google"}")
                            navController.popBackStack()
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
                        onAddToQueue = { controller.addToQueue(it); toast("Añadido a la cola") },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onOpenAlbum = { navController.navigate(Routes.album(it)) },
                        onOpenArtist = { navController.navigate(Routes.artist(it)) },
                        onOpenPlaylist = { navController.navigate(Routes.playlist(it)) }
                    )
                }
                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        engine = engine,
                        accountInfo = accountInfo,
                        authVersion = authVersion,
                        currentVideoId = playbackState.currentTrack?.videoId,
                        refreshTrigger = libraryRefreshTrigger,
                        retapTick = libraryRetapTick,
                        onOpenLogin = { navController.navigate(Routes.LOGIN) },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = { controller.addToQueue(it); toast("Añadido a la cola") },
                        onAddToPlaylist = ::openAddToPlaylist,
                        onOpenLocalPlaylist = { navController.navigate(Routes.localPlaylist(it)) },
                        onOpenRemotePlaylist = { navController.navigate(Routes.playlist(it)) },
                        onOpenArtist = { navController.navigate(Routes.artist(it)) }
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
                        onBack = { navController.popBackStack() },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = { controller.addToQueue(it); toast("Añadido a la cola") },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onOpenArtist = { navController.navigate(Routes.artist(it)) }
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
                        onBack = { navController.popBackStack() },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayTrack = { controller.playTrack(it, autoRadio = true) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = { controller.addToQueue(it); toast("Añadido a la cola") },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onOpenAlbum = { navController.navigate(Routes.album(it)) },
                        onOpenArtist = { navController.navigate(Routes.artist(it)) },
                        onOpenPlaylist = { navController.navigate(Routes.playlist(it)) }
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
                        onBack = { navController.popBackStack() },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = { controller.addToQueue(it); toast("Añadido a la cola") },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onOpenArtist = { navController.navigate(Routes.artist(it)) }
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
                        onBack = { navController.popBackStack() },
                        onPlayTracks = { tracks, idx, shuf -> controller.playTracks(tracks, idx, shuf) },
                        onPlayNext = { controller.playNext(it); toast("Reproducir siguiente") },
                        onAddToQueue = { controller.addToQueue(it); toast("Añadido a la cola") },
                        onToggleLike = ::toggleLikeTrack,
                        onAddToPlaylist = ::openAddToPlaylist,
                        onOpenArtist = { navController.navigate(Routes.artist(it)) }
                    )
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
                    MiniPlayer(
                        state = playbackState,
                        positionFlow = controller.positionMs,
                        settings = settings,
                        hazeState = if (settings.liquidGlassEnabled) mainHazeState else null,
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
                    currentRoute = currentRoute,
                    visualStyle = settings.visualStyle,
                    hazeState = if (settings.liquidGlassEnabled) mainHazeState else null,
                    blurDp = settings.liquidGlassBlurDp,
                    transparency = settings.liquidGlassTransparency,
                    onSelectRoute = { route ->
                        if (route == currentRoute) {
                            when (route) {
                                Routes.HOME -> homeRetapTick++
                                Routes.LIBRARY -> libraryRetapTick++
                                Routes.SEARCH -> searchRetapTick++
                                Routes.SETTINGS -> settingsRetapTick++
                            }
                        } else {
                            dismissActiveInputFocus()
                            navController.navigate(route) {
                                popUpTo(Routes.HOME) { saveState = true }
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
            enter = slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it },
            exit = slideOutVertically(tween(230, easing = FastOutSlowInEasing)) { it }
        ) {
            FullPlayerScreen(
                engine = engine,
                state = playbackState,
                positionFlow = controller.positionMs,
                settings = settings,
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
                onSkipToQueueIndex = controller::skipToQueueIndex,
                onRemoveFromQueue = controller::removeFromQueue,
                onMoveQueueItem = controller::moveQueueItem,
                onMoveQueueItemToPlayNext = controller::moveTrackToPlayNext,
                onToggleLikeTrack = ::toggleLikeTrack,
                onOpenAlbum = { navController.navigate(Routes.album(it)) },
                onOpenArtist = { navController.navigate(Routes.artist(it)) },
                onToast = ::toast
            )
        }

        if (showAccountDialog) {
            AccountDialog(
                account = accountInfo,
                onDismiss = { showAccountDialog = false },
                onSignInClick = {
                    showAccountDialog = false
                    navController.navigate(Routes.LOGIN)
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
