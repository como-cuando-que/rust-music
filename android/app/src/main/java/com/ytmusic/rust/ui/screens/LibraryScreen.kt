package com.ytmusic.rust.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ytmusic.rust.data.AppScreenCache
import com.ytmusic.rust.data.AppSettingsStore
import com.ytmusic.rust.data.VisualStyle
import com.ytmusic.rust.playback.TrackDownloadManager
import com.ytmusic.rust.ui.components.AdaptiveActionButton
import com.ytmusic.rust.ui.components.AdaptiveFilterChip
import com.ytmusic.rust.ui.components.AdaptiveInTreeDialog
import com.ytmusic.rust.ui.components.AdaptivePullRefreshIndicator
import com.ytmusic.rust.ui.components.CenteredLoading
import com.ytmusic.rust.ui.components.TrackRow
import com.ytmusic.rust.ui.components.liquidGlass
import com.ytmusic.rust.ui.components.offlineAwareCoverModel
import com.ytmusic.rust.ui.theme.LocalCoverPalette
import com.ytmusic.rust.ui.theme.LocalPlayerSettings
import com.ytmusic.rust.ui.theme.YtBlack
import com.ytmusic.rust.ui.theme.YtRed
import com.ytmusic.rust.ui.theme.YtSurface
import com.ytmusic.rust.ui.theme.YtSurfaceVariant
import com.ytmusic.rust.ui.theme.YtTextPrimary
import com.ytmusic.rust.ui.theme.YtTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import uniffi.ytmusic_core.AccountInfo
import uniffi.ytmusic_core.BrowseCard
import uniffi.ytmusic_core.LocalPlaylist
import uniffi.ytmusic_core.Track
import uniffi.ytmusic_core.YtMusicEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    engine: YtMusicEngine,
    accountInfo: AccountInfo,
    authVersion: Int,
    currentVideoId: String?,
    refreshTrigger: Int,
    historyVersion: Long = 0L,
    retapTick: Int = 0,
    onOpenLogin: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onRemoveDownload: (String) -> Unit = {},
    onOpenLocalPlaylist: (Long) -> Unit,
    onOpenRemotePlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onToast: (String) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val hasInitialCache = AppScreenCache.libraryLiked != null &&
        AppScreenCache.libraryLoadedAuthVersion == authVersion
    var selectedTab by remember { mutableIntStateOf(AppScreenCache.librarySelectedTab) } // 0 = Me gusta, 1 = Playlists, 2 = Historial
    var liked by remember { mutableStateOf(AppScreenCache.libraryLiked.orEmpty()) }
    var remotePlaylists by remember { mutableStateOf(AppScreenCache.libraryRemotePlaylists.orEmpty()) }
    var playlists by remember { mutableStateOf(AppScreenCache.libraryLocalPlaylists.orEmpty()) }
    var history by remember { mutableStateOf(AppScreenCache.libraryHistory.orEmpty()) }
    var isLoading by remember { mutableStateOf(!hasInitialCache) }
    var isSyncingRemote by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var createOnGoogle by remember { mutableStateOf(accountInfo.signedIn) }
    var playlistToDelete by remember { mutableStateOf<Pair<String, String>?>(null) }
    var localPlaylistToDelete by remember { mutableStateOf<LocalPlaylist?>(null) }
    var showRegenDialog by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    val downloadsVersion by TrackDownloadManager.downloadsVersion.collectAsState()
    val dlStats by TrackDownloadManager.stats.collectAsState()
    val dlSyncMessage by TrackDownloadManager.autoSyncMessage.collectAsState()
    val isRegenerating by TrackDownloadManager.isRegenerating.collectAsState()

    fun reload(isPullRefresh: Boolean = false) {
        scope.launch {
            val hadAnyVisibleContent = liked.isNotEmpty() ||
                remotePlaylists.isNotEmpty() ||
                playlists.isNotEmpty() ||
                history.isNotEmpty()
            if (isPullRefresh) {
                isRefreshing = true
            } else if (!hadAnyVisibleContent) {
                isLoading = true
            }

            // Phase 1: Instant local SQLite read (<5ms) so Library never sits blank waiting on network
            val (localLikedSnap, localPlsSnap, localHistSnap) = withContext(Dispatchers.IO) {
                val unliked = AppScreenCache.sessionUnlikedIds
                val locLiked = runCatching { engine.getLikedTracks() }
                    .getOrDefault(emptyList())
                    .filterNot { it.videoId in unliked }
                val curS = AppSettingsStore.current
                val locPls = runCatching {
                    val existing = engine.getLocalPlaylists()
                    if ((curS.downloadsEnabled || curS.autoDownloadEnabled) && existing.none { it.isDownloadsPlaylist }) {
                        engine.ensureDownloadsPlaylist()
                        engine.getLocalPlaylists()
                    } else {
                        existing
                    }
                }.getOrDefault(emptyList())
                val locHist = runCatching { engine.getPlayHistory(100u) }.getOrDefault(emptyList())
                Triple(locLiked, locPls, locHist)
            }

            val prelimLiked = (localLikedSnap + liked.filterNot { it.videoId in AppScreenCache.sessionUnlikedIds })
                .distinctBy { it.videoId }
            val prelimHist = (localHistSnap + history).distinctBy { it.videoId }
            liked = prelimLiked
            playlists = localPlsSnap
            history = prelimHist
            AppScreenCache.libraryLiked = prelimLiked
            AppScreenCache.libraryLocalPlaylists = localPlsSnap
            AppScreenCache.libraryHistory = prelimHist

            if (!accountInfo.signedIn) {
                remotePlaylists = emptyList()
                AppScreenCache.libraryRemotePlaylists = emptyList()
                AppScreenCache.libraryLoadedAuthVersion = authVersion
                AppScreenCache.libraryLoadedRefreshVersion = refreshTrigger
                isLoading = false
                isSyncingRemote = false
                isRefreshing = false
                return@launch
            }

            // If local SQLite already gave us visible items, unblock the UI immediately while syncing remote in parallel
            if (prelimLiked.isNotEmpty() || localPlsSnap.isNotEmpty() || prelimHist.isNotEmpty() || remotePlaylists.isNotEmpty()) {
                isLoading = false
            }
            isSyncingRemote = true

            // Phase 2: Fetch all 3 remote Google endpoints CONCURRENTLY instead of sequentially
            val (remLiked, remPls, remHist) = withContext(Dispatchers.IO) {
                coroutineScope {
                    val dLiked = async { runCatching { engine.getRemoteLikedTracks() }.getOrNull() }
                    val dPls = async { runCatching { engine.getRemotePlaylists() }.getOrNull() }
                    val dHist = async { runCatching { engine.getRemoteHistory() }.getOrNull() }
                    Triple(dLiked.await(), dPls.await(), dHist.await())
                }
            }

            val unliked = AppScreenCache.sessionUnlikedIds
            val freshLocalLiked = withContext(Dispatchers.IO) {
                runCatching { engine.getLikedTracks() }.getOrDefault(localLikedSnap)
            }
            val mergedLiked = (freshLocalLiked + remLiked.orEmpty())
                .filterNot { it.videoId in unliked }
                .distinctBy { it.videoId }
            val mergedRemPls = remPls ?: remotePlaylists
            val mergedHist = (localHistSnap + remHist.orEmpty() + history).distinctBy { it.videoId }

            liked = mergedLiked
            remotePlaylists = mergedRemPls
            playlists = localPlsSnap
            history = mergedHist

            AppScreenCache.libraryLiked = mergedLiked
            AppScreenCache.libraryRemotePlaylists = mergedRemPls
            AppScreenCache.libraryLocalPlaylists = localPlsSnap
            AppScreenCache.libraryHistory = mergedHist
            AppScreenCache.libraryLoadedAuthVersion = authVersion
            AppScreenCache.libraryLoadedRefreshVersion = refreshTrigger

            isLoading = false
            isSyncingRemote = false
            isRefreshing = false
        }
    }

    LaunchedEffect(historyVersion) {
        if (historyVersion == 0L) return@LaunchedEffect
        val localHist = withContext(Dispatchers.IO) {
            runCatching { engine.getPlayHistory(100u) }.getOrDefault(emptyList())
        }
        val merged = (localHist + history).distinctBy { it.videoId }
        history = merged
        AppScreenCache.libraryHistory = merged
    }

    LaunchedEffect(downloadsVersion) {
        if (downloadsVersion == 0L) return@LaunchedEffect
        val locPls = withContext(Dispatchers.IO) {
            runCatching { engine.getLocalPlaylists() }.getOrDefault(playlists)
        }
        playlists = locPls
        AppScreenCache.libraryLocalPlaylists = locPls
    }

    LaunchedEffect(authVersion, refreshTrigger) {
        createOnGoogle = accountInfo.signedIn
        // Immediately reflect any pre-warmed or optimistically updated AppScreenCache items
        AppScreenCache.libraryLiked?.let { liked = it }
        AppScreenCache.libraryRemotePlaylists?.let { remotePlaylists = it }
        AppScreenCache.libraryLocalPlaylists?.let { playlists = it }
        AppScreenCache.libraryHistory?.let { history = it }

        val isCacheFresh = AppScreenCache.libraryLiked != null &&
            (!accountInfo.signedIn || AppScreenCache.libraryRemotePlaylists != null) &&
            AppScreenCache.libraryLoadedAuthVersion == authVersion &&
            AppScreenCache.libraryLoadedRefreshVersion == refreshTrigger
        if (isCacheFresh) {
            isLoading = false
            isSyncingRemote = false
        } else {
            reload()
        }
    }

    // Explicit refresh ONLY when user taps the active "Biblioteca" tab a second time
    var handledRetap by remember { mutableIntStateOf(retapTick) }
    LaunchedEffect(retapTick) {
        if (retapTick > handledRetap) {
            handledRetap = retapTick
            reload()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YtBlack)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Biblioteca",
                    color = YtTextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                if (accountInfo.signedIn) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isSyncingRemote) {
                                "Sincronizando con ${accountInfo.name ?: "Google"}…"
                            } else {
                                "Sincronizado con ${accountInfo.name ?: "tu cuenta de Google"}"
                            },
                            color = YtRed,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isSyncingRemote) {
                            CircularProgressIndicator(
                                color = YtRed,
                                strokeWidth = 1.6.dp,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }
            IconButton(onClick = { reload() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Actualizar", tint = YtTextPrimary)
            }
            if (selectedTab == 1) {
                IconButton(onClick = {
                    createOnGoogle = accountInfo.signedIn
                    showCreateDialog = true
                }) {
                    Icon(Icons.Filled.Add, contentDescription = "Nueva playlist", tint = YtTextPrimary)
                }
            }
            if (selectedTab == 2 && history.isNotEmpty()) {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { engine.clearPlayHistory() } }
                        history = emptyList()
                        AppScreenCache.libraryHistory = emptyList()
                        reload(isPullRefresh = true)
                    }
                }) {
                    Text("Limpiar", color = YtRed)
                }
            }
        }

    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU

        if (!accountInfo.signedIn) {
            val bannerShape = RoundedCornerShape(if (isMatYou) 28.dp else 14.dp)
            val bannerMod = when {
                settings.visualStyle == VisualStyle.LIQUID_GLASS -> Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
                    .liquidGlass(
                        enabled = true,
                        shape = bannerShape,
                        hazeState = null,
                        transparency = settings.liquidGlassTransparency,
                        elevated = false,
                        borderWidth = 0.85.dp
                    )
                settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null -> Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
                    .clip(bannerShape)
                    .background(coverPalette.primaryContainer.copy(alpha = 0.45f))
                else -> Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
                    .clip(bannerShape)
                    .background(YtSurfaceVariant)
            }
            Row(
                modifier = bannerMod
                    .clickable(onClick = onOpenLogin)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.AccountCircle, null, tint = YtRed, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Conectar cuenta de Google",
                        color = YtTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Ver tus playlists, Me gusta e historial",
                        color = YtTextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Me gusta", "Playlists", "Historial").forEachIndexed { idx, label ->
                AdaptiveFilterChip(
                    selected = selectedTab == idx,
                    onClick = {
                        selectedTab = idx
                        AppScreenCache.librarySelectedTab = idx
                    },
                    label = label
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        val activeTabEmptyAndLoading = (isLoading || isSyncingRemote) && when (selectedTab) {
            0 -> liked.isEmpty()
            1 -> remotePlaylists.isEmpty() && playlists.isEmpty()
            else -> history.isEmpty()
        }

        if (activeTabEmptyAndLoading) {
            CenteredLoading()
        } else PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { reload(isPullRefresh = true) },
            state = pullState,
            indicator = {
                AdaptivePullRefreshIndicator(
                    state = pullState,
                    isRefreshing = isRefreshing
                )
            },
            modifier = Modifier.weight(1f)
        ) {
            when (selectedTab) {
                0 -> {
                    if (liked.isEmpty()) {
                        EmptyHint("Aún no tienes canciones con Me gusta.\nPulsa el corazón en cualquier canción.")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 184.dp)) {
                            item {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AdaptiveActionButton(
                                        text = "Reproducir",
                                        icon = Icons.Filled.PlayArrow,
                                        primary = true,
                                        onClick = { onPlayTracks(liked, 0, false) }
                                    )
                                    AdaptiveActionButton(
                                        text = "Aleatorio",
                                        icon = Icons.Filled.Shuffle,
                                        primary = false,
                                        onClick = { onPlayTracks(liked, 0, true) }
                                    )
                                }
                            }
                            itemsIndexed(
                                items = liked,
                                key = { idx, t -> "liked_${idx}_${t.videoId}" },
                                contentType = { _, _ -> "track_row" }
                            ) { idx, track ->
                                TrackRow(
                                    track = track,
                                    isPlaying = track.videoId == currentVideoId,
                                    onClick = { onPlayTracks(liked, idx, false) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onToggleLike = { onToggleLike(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onDownload = { onDownloadTrack(track) },
                                    onRemoveDownload = { onRemoveDownload(track.videoId) },
                                    onOpenArtist = onOpenArtist
                                )
                            }
                        }
                    }
                }
                1 -> {
                    val downloadsPl = playlists.firstOrNull { it.isDownloadsPlaylist }
                    val otherLocalPlaylists = playlists.filterNot { it.isDownloadsPlaylist }
                    val dlMap by TrackDownloadManager.downloads.collectAsState()
                    if (downloadsPl == null && remotePlaylists.isEmpty() && otherLocalPlaylists.isEmpty()) {
                        EmptyHint("No tienes playlists todavía.\nPulsa + para crear una.")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 184.dp)) {
                            if (downloadsPl != null) {
                                item(key = "pinned_downloads_pl", contentType = "downloads_pl") {
                                    val sizeMb = String.format(Locale.US, "%.1f", dlStats.totalSizeBytes / (1024f * 1024f))
                                    val subText = dlSyncMessage
                                        ?: "${downloadsPl.trackCount} canciones • ${dlStats.autoCount} auto · ${dlStats.manualCount} propias • $sizeMb MB"
                                    val firstDlVid = dlMap.values.firstOrNull { it.status == uniffi.ytmusic_core.DownloadStatus.COMPLETED }?.track?.videoId
                                    val coverModel = offlineAwareCoverModel(firstDlVid, downloadsPl.coverUrl)
                                    val cardShape = RoundedCornerShape(if (isMatYou) 26.dp else 16.dp)
                                    val dlCardMod = when {
                                        settings.visualStyle == VisualStyle.LIQUID_GLASS -> Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp)
                                            .liquidGlass(
                                                enabled = true,
                                                shape = cardShape,
                                                hazeState = null,
                                                transparency = settings.liquidGlassTransparency,
                                                elevated = true,
                                                borderWidth = 0.95.dp
                                            )
                                        isMatYou && coverPalette != null -> Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp)
                                            .clip(cardShape)
                                            .background(coverPalette.primaryContainer.copy(alpha = 0.62f))
                                            .border(1.dp, coverPalette.primaryAccent.copy(alpha = 0.30f), cardShape)
                                        else -> Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp)
                                            .clip(cardShape)
                                            .background(YtSurfaceVariant)
                                    }
                                    Row(
                                        modifier = dlCardMod
                                            .clickable { onOpenLocalPlaylist(downloadsPl.id) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(if (isMatYou) 18.dp else 10.dp))
                                                .background(YtRed.copy(alpha = 0.20f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (coverModel != null && coverModel.toString().isNotBlank()) {
                                                AsyncImage(
                                                    model = coverModel,
                                                    contentDescription = downloadsPl.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Filled.DownloadDone,
                                                    contentDescription = null,
                                                    tint = if (isMatYou && coverPalette != null) coverPalette.primaryAccent else YtRed
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    downloadsPl.name,
                                                    color = YtTextPrimary,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(YtRed.copy(alpha = 0.18f))
                                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        "OFFLINE",
                                                        color = if (isMatYou && coverPalette != null) coverPalette.primaryAccent else YtRed,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            Text(
                                                subText,
                                                color = if (dlSyncMessage != null) YtRed else YtTextSecondary,
                                                fontSize = 12.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            enabled = !isRegenerating,
                                            onClick = { showRegenDialog = true }
                                        ) {
                                            if (isRegenerating) {
                                                CircularProgressIndicator(
                                                    color = YtRed,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Filled.Refresh,
                                                    contentDescription = "Renovar lista de descargas",
                                                    tint = if (isMatYou && coverPalette != null) coverPalette.primaryAccent else YtRed
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (remotePlaylists.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Playlists de YouTube Music",
                                        color = YtTextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                                items(
                                    items = remotePlaylists,
                                    key = { rpl -> "rpl_${rpl.browseId ?: rpl.title}" },
                                    contentType = { "remote_pl" }
                                ) { rpl ->
                                    val bid = rpl.browseId ?: return@items
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenRemotePlaylist(bid) }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(if (isMatYou) 18.dp else 8.dp))
                                                .background(YtSurfaceVariant),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!rpl.thumbnailUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = rpl.thumbnailUrl,
                                                    contentDescription = rpl.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(Icons.Filled.QueueMusic, null, tint = YtTextSecondary)
                                            }
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                rpl.title,
                                                color = YtTextPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                rpl.subtitle.ifBlank { "YouTube Music" },
                                                color = YtTextSecondary,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val isUserRemotePlaylist = bid != "VLLM" &&
                                            !bid.startsWith("VLRD") &&
                                            !bid.startsWith("VLOLAK")
                                        if (isUserRemotePlaylist) {
                                            IconButton(onClick = { playlistToDelete = bid to rpl.title }) {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = "Eliminar playlist",
                                                    tint = YtTextSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (otherLocalPlaylists.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Playlists locales",
                                        color = YtTextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                                items(
                                    items = otherLocalPlaylists,
                                    key = { "lpl_${it.id}" },
                                    contentType = { "local_pl" }
                                ) { pl ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenLocalPlaylist(pl.id) }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(if (isMatYou) 18.dp else 8.dp))
                                                .background(YtSurfaceVariant),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!pl.coverUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = pl.coverUrl,
                                                    contentDescription = pl.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Filled.QueueMusic,
                                                    contentDescription = null,
                                                    tint = YtTextSecondary
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                pl.name,
                                                color = YtTextPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${pl.trackCount} canciones • Local",
                                                color = YtTextSecondary,
                                                fontSize = 12.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { localPlaylistToDelete = pl }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Eliminar", tint = YtTextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (history.isEmpty()) {
                        EmptyHint("Tu historial de reproducción aparecerá aquí.")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 184.dp)) {
                            itemsIndexed(
                                items = history,
                                key = { idx, t -> "hist_${idx}_${t.videoId}" },
                                contentType = { _, _ -> "track_row" }
                            ) { idx, track ->
                                TrackRow(
                                    track = track,
                                    isPlaying = track.videoId == currentVideoId,
                                    onClick = { onPlayTracks(history, idx, false) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onToggleLike = { onToggleLike(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onDownload = { onDownloadTrack(track) },
                                    onRemoveDownload = { onRemoveDownload(track.videoId) },
                                    onOpenArtist = onOpenArtist
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val dialogSettings = LocalPlayerSettings.current
    val dialogCoverPalette = LocalCoverPalette.current
    val onAccent = if (dialogSettings.visualStyle == VisualStyle.MATERIAL_YOU) {
        dialogCoverPalette?.onPrimary ?: Color(0xFF101218)
    } else {
        Color.White
    }

    localPlaylistToDelete?.let { pl ->
        AdaptiveInTreeDialog(
            onDismissRequest = { localPlaylistToDelete = null },
            title = "Eliminar playlist local",
            confirmButton = {
                TextButton(
                    onClick = {
                        localPlaylistToDelete = null
                        scope.launch {
                            withContext(Dispatchers.IO) { runCatching { engine.deletePlaylist(pl.id) } }
                            reload()
                        }
                    }
                ) { Text("Eliminar", color = Color(0xFFFF6E6E), fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { localPlaylistToDelete = null }) {
                    Text("Cancelar", color = YtTextSecondary)
                }
            }
        ) {
            Text(
                "¿Quieres eliminar «${pl.name}» de tu biblioteca local? Esta acción no se puede deshacer.",
                color = YtTextSecondary,
                fontSize = 14.sp
            )
        }
    }

    if (showRegenDialog) {
        AdaptiveInTreeDialog(
            onDismissRequest = { showRegenDialog = false },
            title = "Renovar lista de descargas",
            dismissButton = {
                TextButton(onClick = { showRegenDialog = false }) {
                    Text("Cancelar", color = YtTextSecondary)
                }
            }
        ) {
            Text(
                "Elige si quieres conservar tus descargas propias (${dlStats.manualCount}) o borrar toda la lista para generar una nueva.",
                color = YtTextSecondary,
                fontSize = 13.5.sp
            )
            Button(
                onClick = {
                    showRegenDialog = false
                    scope.launch {
                        val removed = TrackDownloadManager.regenerateAutoPlaylist(includeManual = false)
                        onToast("Renovada: $removed auto eliminadas (descargas propias conservadas)")
                        reload()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = onAccent),
                shape = androidx.compose.foundation.shape.CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Conservar mis descargas propias", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = {
                    showRegenDialog = false
                    scope.launch {
                        val removed = TrackDownloadManager.regenerateAutoPlaylist(includeManual = true)
                        onToast("Lista borrada ($removed canciones) y regenerando nueva")
                        reload()
                    }
                },
                shape = androidx.compose.foundation.shape.CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Borrar todo (incluyendo propias)", color = Color(0xFFFF6E6E), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }

    playlistToDelete?.let { (pid, title) ->
        AdaptiveInTreeDialog(
            onDismissRequest = { playlistToDelete = null },
            title = "Eliminar playlist",
            confirmButton = {
                TextButton(
                    onClick = {
                        playlistToDelete = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                runCatching { engine.deleteRemotePlaylist(pid) }
                            }
                            reload(isPullRefresh = true)
                        }
                    }
                ) { Text("Eliminar", color = Color(0xFFFF6E6E), fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) {
                    Text("Cancelar", color = YtTextSecondary)
                }
            }
        ) {
            Text(
                "¿Quieres eliminar «$title» de tu cuenta de YouTube Music?",
                color = YtTextSecondary,
                fontSize = 14.sp
            )
        }
    }

    if (showCreateDialog) {
        AdaptiveInTreeDialog(
            onDismissRequest = { showCreateDialog = false },
            title = "Nueva playlist",
            confirmButton = {
                Button(
                    enabled = newPlaylistName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = onAccent),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    onClick = {
                        val name = newPlaylistName.trim()
                        val useGoogle = createOnGoogle && accountInfo.signedIn
                        showCreateDialog = false
                        newPlaylistName = ""
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                if (useGoogle) {
                                    runCatching { engine.createRemotePlaylist(name) }
                                } else {
                                    engine.createPlaylist(name)
                                }
                            }
                            reload()
                        }
                    }
                ) { Text("Crear", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancelar", color = YtTextSecondary)
                }
            }
        ) {
            OutlinedTextField(
                value = newPlaylistName,
                onValueChange = { newPlaylistName = it },
                label = { Text("Nombre") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (accountInfo.signedIn) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { createOnGoogle = !createOnGoogle }
                ) {
                    Checkbox(
                        checked = createOnGoogle,
                        onCheckedChange = { createOnGoogle = it },
                        colors = CheckboxDefaults.colors(checkedColor = YtRed, checkmarkColor = onAccent)
                    )
                    Text("Guardar en mi cuenta de Google", color = YtTextPrimary, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = YtTextSecondary, fontSize = 15.sp, lineHeight = 22.sp)
    }
}
