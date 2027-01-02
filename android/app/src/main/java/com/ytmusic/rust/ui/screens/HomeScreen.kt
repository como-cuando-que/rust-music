package com.ytmusic.rust.ui.screens

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ytmusic.rust.R
import com.ytmusic.rust.data.AppScreenCache
import com.ytmusic.rust.data.AppSettingsStore
import com.ytmusic.rust.data.HomeShelfCategory
import com.ytmusic.rust.data.HomeShelfStyle
import com.ytmusic.rust.data.NetworkMonitor
import com.ytmusic.rust.data.PlayerSettings
import com.ytmusic.rust.data.VisualStyle
import com.ytmusic.rust.data.classifyHomeShelfCategory
import com.ytmusic.rust.playback.TrackDownloadManager
import com.ytmusic.rust.ui.components.AdaptiveFilterChip
import com.ytmusic.rust.ui.components.AdaptivePullRefreshIndicator
import com.ytmusic.rust.ui.components.CarouselCardItem
import com.ytmusic.rust.ui.components.CenteredLoading
import com.ytmusic.rust.ui.components.ErrorStateBox
import com.ytmusic.rust.ui.components.HorizontalFourRowShelf
import com.ytmusic.rust.ui.components.liquidGlass
import com.ytmusic.rust.ui.components.toTrack
import com.ytmusic.rust.ui.theme.LocalCoverPalette
import com.ytmusic.rust.ui.theme.YtBlack
import com.ytmusic.rust.ui.theme.YtRed
import com.ytmusic.rust.ui.theme.YtSurfaceVariant
import com.ytmusic.rust.ui.theme.YtTextPrimary
import com.ytmusic.rust.ui.theme.YtTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.ytmusic_core.AccountInfo
import uniffi.ytmusic_core.BrowseCard
import uniffi.ytmusic_core.DownloadOrigin
import uniffi.ytmusic_core.DownloadStatus
import uniffi.ytmusic_core.ItemKind
import java.util.Random
import uniffi.ytmusic_core.Shelf
import uniffi.ytmusic_core.Track
import uniffi.ytmusic_core.YtMusicEngine

private val HOME_SUB_TABS = listOf("Para ti", "Mixes", "Vídeos", "Explorar")
private const val MIX_SHELF_TITLE = "Me gusta y sugerencias"

private fun Track.toBrowseCard(): BrowseCard = BrowseCard(
    kind = ItemKind.SONG,
    title = title,
    subtitle = if (durationText.isNullOrBlank()) artistDisplay else "$artistDisplay • $durationText",
    videoId = videoId,
    browseId = null,
    playlistId = null,
    thumbnailUrl = thumbnailUrl,
    durationText = durationText,
    artistBrowseId = artists.firstOrNull()?.browseId
)

private fun shelfPriorityForYou(title: String): Int {
    val l = title.lowercase()
    return when {
        l.contains("volver a escuchar") || l.contains("listen again") -> 0
        l.contains("favoritos olvidados") || l.contains("forgotten") -> 1
        l == MIX_SHELF_TITLE.lowercase() -> 2
        else -> 3
    }
}

private fun isVideoShelf(s: Shelf): Boolean {
    val l = s.title.lowercase()
    if (l.contains("vídeo") || l.contains("video") || l.contains("en vivo") ||
        l.contains("live") || l.contains("presentacion") || l.contains("actuacion")
    ) return true
    if (s.items.isNotEmpty() && s.items.count { it.kind == ItemKind.VIDEO } * 2 >= s.items.size) return true
    return false
}

private fun isExploreShelf(s: Shelf): Boolean {
    val l = s.title.lowercase()
    return l.contains("tendencia") || l.contains("lanzamiento") || l.contains("nuevo") ||
        l.contains("chart") || l.contains("top")
}

private fun isMixShelf(s: Shelf): Boolean {
    val l = s.title.lowercase()
    return l.contains("mix") || l.contains("cover") || l.contains("remix") ||
        l.contains("clásico") || l.contains("clasico") || l.contains("esencial") ||
        l.contains("lista") || l.contains("playlist") || l.contains("hit") ||
        l.contains("amor") || l.contains("alegre") || l.contains("tropical") ||
        l.contains("año nuevo") || l.contains("ánimo") || l.contains("animo") ||
        l.contains("archivo") || l.contains("temát") || l.contains("temat")
}

private fun deduplicateShelves(raw: List<Shelf>): List<Shelf> {
    val seen = HashSet<String>()
    val out = ArrayList<Shelf>(raw.size)
    for (s in raw) {
        if (s.items.isEmpty()) continue
        val key = s.title.trim().lowercase()
        if (key.isEmpty() || seen.add(key)) {
            out.add(s)
        }
    }
    return out
}

private fun classifyHomeTabShelves(
    tab: Int,
    homeShelves: List<Shelf>,
    exploreShelves: List<Shelf>,
    mixShelf: Shelf?
): List<Shelf> {
    return when (tab) {
        0 -> { // Para ti
            val list = mutableListOf<Shelf>()
            if (mixShelf != null && mixShelf.items.isNotEmpty()) list.add(mixShelf)
            val candidates = homeShelves.filter { s ->
                val p = shelfPriorityForYou(s.title)
                p < 2 || (!isVideoShelf(s) && !isMixShelf(s) && !isExploreShelf(s))
            }
            val merged = deduplicateShelves(candidates + list)
            val sorted = merged.sortedBy { shelfPriorityForYou(it.title) }
            if (sorted.size <= 1 && homeShelves.isNotEmpty()) {
                deduplicateShelves(homeShelves + list).sortedBy { shelfPriorityForYou(it.title) }
            } else {
                sorted
            }
        }
        1 -> { // Mixes
            val mixes = homeShelves.filter { isMixShelf(it) && shelfPriorityForYou(it.title) >= 3 }
            deduplicateShelves(mixes.ifEmpty { homeShelves.filter { !it.isList } })
        }
        2 -> { // Vídeos
            deduplicateShelves((homeShelves + exploreShelves).filter { isVideoShelf(it) })
        }
        else -> { // Explorar
            val expFromHome = homeShelves.filter { isExploreShelf(it) && !isVideoShelf(it) }
            val expClean = exploreShelves.filter { !isVideoShelf(it) }
            deduplicateShelves(expClean + expFromHome).ifEmpty { deduplicateShelves(exploreShelves) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    engine: YtMusicEngine,
    settings: PlayerSettings,
    accountInfo: AccountInfo,
    authVersion: Int,
    currentVideoId: String?,
    isOnline: Boolean = true,
    retapTick: Int = 0,
    onOpenAccount: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit = { list, idx, _ -> list.getOrNull(idx)?.let(onPlayTrack) },
    onOpenDownloadsPlaylist: () -> Unit = {},
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onRemoveDownload: (String) -> Unit = {},
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(AppScreenCache.homeSelectedTab.coerceIn(0, HOME_SUB_TABS.lastIndex)) }
    var homeShelves by remember {
        mutableStateOf(
            if (AppScreenCache.homeLoadedAuthVersion == authVersion) AppScreenCache.homeShelves.orEmpty()
            else emptyList()
        )
    }
    var exploreShelves by remember {
        mutableStateOf(
            if (AppScreenCache.homeLoadedAuthVersion == authVersion) AppScreenCache.exploreShelves.orEmpty()
            else emptyList()
        )
    }
    var mixShelf by remember {
        mutableStateOf(
            if (AppScreenCache.homeLoadedAuthVersion == authVersion) AppScreenCache.homeMixShelf
            else null
        )
    }
    var isLoading by remember { mutableStateOf(homeShelves.isEmpty() && exploreShelves.isEmpty()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val pullState = rememberPullToRefreshState()

    val tabListStates = remember { List(HOME_SUB_TABS.size) { androidx.compose.foundation.lazy.LazyListState() } }

    fun loadAll(isPullRefresh: Boolean = false) {
        scope.launch {
            if (isPullRefresh) isRefreshing = true else isLoading = true
            errorMsg = null
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val firstHome = engine.getHome()
                    val collectedHome = firstHome.shelves.toMutableList()
                    var nextTok = firstHome.continuation
                    // Chain up to 3 continuation pages so Home starts rich (~10-14 shelves)
                    var pages = 0
                    while (!nextTok.isNullOrBlank() && pages < 3) {
                        val cont = runCatching { engine.getHomeContinuation(nextTok!!) }.getOrNull() ?: break
                        collectedHome.addAll(cont.shelves)
                        nextTok = cont.continuation
                        pages++
                    }
                    val dedupHome = deduplicateShelves(collectedHome)
                    val exp = runCatching { engine.getExplore().shelves }.getOrDefault(emptyList())
                    val dedupExp = deduplicateShelves(exp)

                    // Build synthetic "Me gusta y sugerencias" interleaved shelf
                    val liked = AppScreenCache.libraryLiked
                        ?: runCatching { engine.getLikedTracks() }.getOrDefault(emptyList())
                    val hist = runCatching { engine.getPlayHistory(15u) }.getOrDefault(emptyList())
                    val userPool = (liked.shuffled().take(12) + hist.shuffled().take(8))
                        .distinctBy { it.videoId }
                        .map { it.toBrowseCard() }

                    val homeSongs = dedupHome
                        .flatMap { it.items }
                        .filter { (it.kind == ItemKind.SONG || it.kind == ItemKind.VIDEO) && !it.videoId.isNullOrBlank() }
                        .distinctBy { it.videoId }
                        .shuffled()
                        .toMutableList()

                    if (homeSongs.size < 6) {
                        val seedId = userPool.firstOrNull()?.videoId
                            ?: dedupHome.flatMap { it.items }.firstOrNull { !it.videoId.isNullOrBlank() }?.videoId
                        if (!seedId.isNullOrBlank()) {
                            val radioCards = runCatching { engine.getRadioQueue(seedId) }
                                .getOrDefault(emptyList())
                                .map { it.toBrowseCard() }
                            homeSongs.addAll(radioCards)
                        }
                    }
                    val suggestionPool = homeSongs
                        .distinctBy { it.videoId }
                        .filter { cand -> userPool.none { it.videoId == cand.videoId } }

                    val mixed = mutableListOf<BrowseCard>()
                    val maxLen = maxOf(userPool.size, suggestionPool.size)
                    var i = 0
                    while (i < maxLen && mixed.size < 20) {
                        userPool.getOrNull(i)?.let { mixed.add(it) }
                        if (mixed.size < 20) suggestionPool.getOrNull(i)?.let { mixed.add(it) }
                        i++
                    }
                    val builtMix = if (mixed.isNotEmpty()) {
                        Shelf(title = MIX_SHELF_TITLE, items = mixed, isList = true)
                    } else null

                    Triple(Triple(dedupHome, nextTok, dedupExp), builtMix, Unit)
                }
            }
            res.onSuccess { (triple, builtMix, _) ->
                val (dedupHome, nextTok, dedupExp) = triple
                AppScreenCache.isConfirmedOffline = false
                AppScreenCache.homeShelves = dedupHome
                AppScreenCache.homeContinuation = nextTok
                AppScreenCache.exploreShelves = dedupExp
                AppScreenCache.homeMixShelf = builtMix
                AppScreenCache.homeLoadedAuthVersion = authVersion
                homeShelves = dedupHome
                exploreShelves = dedupExp
                mixShelf = builtMix
                isLoading = false
                isRefreshing = false
            }.onFailure { err ->
                val msg = err.message.orEmpty()
                val looksOffline = !isOnline ||
                    msg.contains("Network error", ignoreCase = true) ||
                    msg.contains("dns", ignoreCase = true) ||
                    msg.contains("timeout", ignoreCase = true) ||
                    msg.contains("Unable to resolve", ignoreCase = true) ||
                    msg.contains("Connect", ignoreCase = true)
                if (looksOffline) {
                    AppScreenCache.isConfirmedOffline = true
                    errorMsg = null
                } else {
                    errorMsg = msg.ifBlank { "No se pudo cargar el contenido" }
                }
                isLoading = false
                isRefreshing = false
            }
        }
    }

    fun loadMoreHome() {
        val token = AppScreenCache.homeContinuation ?: return
        if (token.isBlank() || isLoadingMore) return
        isLoadingMore = true
        scope.launch {
            val next = withContext(Dispatchers.IO) {
                runCatching { engine.getHomeContinuation(token) }.getOrNull()
            }
            if (next != null) {
                AppScreenCache.homeContinuation = next.continuation
                if (next.shelves.isNotEmpty()) {
                    val merged = deduplicateShelves(homeShelves + next.shelves)
                    AppScreenCache.homeShelves = merged
                    homeShelves = merged
                }
            } else {
                AppScreenCache.homeContinuation = null
            }
            isLoadingMore = false
        }
    }

    LaunchedEffect(authVersion) {
        if (!isOnline || AppScreenCache.isConfirmedOffline) {
            isLoading = false
            return@LaunchedEffect
        }
        if (AppScreenCache.homeLoadedAuthVersion == authVersion &&
            AppScreenCache.homeShelves != null
        ) {
            homeShelves = AppScreenCache.homeShelves.orEmpty()
            exploreShelves = AppScreenCache.exploreShelves.orEmpty()
            mixShelf = AppScreenCache.homeMixShelf
            isLoading = false
            errorMsg = null
        } else {
            loadAll(isPullRefresh = false)
        }
    }

    // Explicit refresh ONLY when user taps the active "Inicio" tab a second time
    var handledRetap by remember { mutableIntStateOf(retapTick) }
    LaunchedEffect(retapTick) {
        if (retapTick > handledRetap) {
            handledRetap = retapTick
            runCatching { tabListStates[selectedTab].animateScrollToItem(0) }
            loadAll(isPullRefresh = homeShelves.isNotEmpty())
        }
    }

    fun handleCardClick(card: BrowseCard) {
        when (card.kind) {
            ItemKind.SONG, ItemKind.VIDEO -> card.toTrack()?.let(onPlayTrack)
            ItemKind.ALBUM -> card.browseId?.let(onOpenAlbum)
            ItemKind.ARTIST -> card.browseId?.let(onOpenArtist)
            ItemKind.PLAYLIST -> card.browseId?.let(onOpenPlaylist)
        }
    }

    val curTabState = tabListStates[selectedTab]
    val downloadsMap by TrackDownloadManager.downloads.collectAsState()
    val completedDownloads = remember(downloadsMap) {
        downloadsMap.values
            .filter { it.status == DownloadStatus.COMPLETED }
            .sortedByDescending { it.downloadedAt }
    }
    val offlineTracks = remember(completedDownloads) { completedDownloads.map { it.track } }
    val manualOfflineTracks = remember(completedDownloads) {
        completedDownloads.filter { it.origin == DownloadOrigin.MANUAL }.map { it.track }
    }

    val showOfflineMode = !isOnline || AppScreenCache.isConfirmedOffline
    var offlineShuffleSeed by remember { mutableLongStateOf(AppScreenCache.offlineShuffleSeed) }
    var likedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var mostPlayedIds by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(downloadsMap.size, showOfflineMode) {
        if (!showOfflineMode) return@LaunchedEffect
        val (lk, mp) = withContext(Dispatchers.IO) {
            val lIds = runCatching { engine.getLikedTracks() }
                .getOrDefault(emptyList())
                .mapTo(HashSet()) { it.videoId }
            val mIds = runCatching { engine.getMostPlayedTracks(100u) }
                .getOrDefault(emptyList())
                .map { it.videoId }
            lIds to mIds
        }
        likedIds = lk
        mostPlayedIds = mp
    }

    var wasOffline by remember { mutableStateOf(showOfflineMode) }
    LaunchedEffect(isOnline) {
        if (!isOnline) {
            wasOffline = true
            isLoading = false
            isRefreshing = false
        } else if (wasOffline || AppScreenCache.isConfirmedOffline) {
            wasOffline = false
            AppScreenCache.isConfirmedOffline = false
            loadAll(isPullRefresh = homeShelves.isNotEmpty())
        }
    }

    // Distinct, non-duplicate offline sections powered by local SQLite likes/play counts + artist/album grouping
    data class OfflineCardAction(
        val card: BrowseCard,
        val queueTracks: List<Track>,
        val startIndex: Int
    )
    data class OfflineSection(
        val title: String,
        val category: HomeShelfCategory,
        val entries: List<OfflineCardAction>,
        val isList: Boolean
    )

    val offlineSections = remember(completedDownloads, likedIds, mostPlayedIds, offlineShuffleSeed) {
        if (completedDownloads.isEmpty()) return@remember emptyList()
        val allTracks = completedDownloads.map { it.track }
        val trackById = allTracks.associateBy { it.videoId }
        val sections = mutableListOf<OfflineSection>()

        // 1. Quick Picks shuffled deterministically by session seed (pull-to-refresh rotates it)
        val quickQueue = allTracks.shuffled(Random(offlineShuffleSeed)).take(20)
        val quickTopIds = quickQueue.take(8).mapTo(HashSet()) { it.videoId }
        sections.add(
            OfflineSection(
                title = "Selección rápida sin conexión",
                category = HomeShelfCategory.QUICK_PICKS,
                entries = quickQueue.mapIndexed { idx, tr ->
                    OfflineCardAction(tr.toBrowseCard(), quickQueue, idx)
                },
                isList = true
            )
        )

        // 2. Favorites downloaded (most played -> liked -> manually downloaded)
        val favList = LinkedHashMap<String, Track>()
        for (vid in mostPlayedIds) {
            trackById[vid]?.let { favList.putIfAbsent(vid, it) }
        }
        for (vid in likedIds) {
            trackById[vid]?.let { favList.putIfAbsent(vid, it) }
        }
        for (tr in manualOfflineTracks) {
            favList.putIfAbsent(tr.videoId, tr)
        }
        val favTracks = favList.values.toList()
        if (favTracks.isNotEmpty()) {
            sections.add(
                OfflineSection(
                    title = "Tus favoritas descargadas",
                    category = HomeShelfCategory.LISTEN_AGAIN,
                    entries = favTracks.take(18).mapIndexed { idx, tr ->
                        OfflineCardAction(tr.toBrowseCard(), favTracks, idx)
                    },
                    isList = false
                )
            )
        }

        // 3. Mixes grouped by primary artist (>= 2 downloaded tracks)
        val byArtist = LinkedHashMap<String, MutableList<Track>>()
        for (tr in allTracks) {
            val primary = tr.artists.firstOrNull()?.name?.trim().orEmpty()
                .ifBlank {
                    tr.artistDisplay
                        .split(",", "•", "&", "feat.", "ft.")
                        .firstOrNull()
                        ?.trim()
                        .orEmpty()
                }
            if (primary.isNotBlank()) {
                byArtist.getOrPut(primary) { mutableListOf() }.add(tr)
            }
        }
        val artistMixEntries = byArtist.entries
            .filter { it.value.size >= 2 }
            .sortedByDescending { it.value.size }
            .take(14)
            .map { (artistName, tracks) ->
                val rep = tracks.first()
                OfflineCardAction(
                    card = BrowseCard(
                        kind = ItemKind.PLAYLIST,
                        title = "Mix de $artistName",
                        subtitle = "${tracks.size} canciones sin conexión",
                        videoId = rep.videoId,
                        browseId = null,
                        playlistId = null,
                        thumbnailUrl = rep.thumbnailUrl,
                        durationText = null,
                        artistBrowseId = rep.artists.firstOrNull()?.browseId
                    ),
                    queueTracks = tracks,
                    startIndex = 0
                )
            }
        if (artistMixEntries.isNotEmpty()) {
            sections.add(
                OfflineSection(
                    title = "Mixes por artista en tu dispositivo",
                    category = HomeShelfCategory.MIXES,
                    entries = artistMixEntries,
                    isList = false
                )
            )
        }

        // 4. Albums (>= 2 downloaded tracks) + freshly added tracks not in top Quick Picks
        val byAlbum = LinkedHashMap<String, MutableList<Track>>()
        for (tr in allTracks) {
            val alb = tr.albumTitle?.trim().orEmpty()
            if (alb.isNotBlank()) {
                byAlbum.getOrPut(alb) { mutableListOf() }.add(tr)
            }
        }
        val albumEntries = byAlbum.entries
            .filter { it.value.size >= 2 }
            .sortedByDescending { it.value.size }
            .take(10)
            .map { (albumName, tracks) ->
                val rep = tracks.first()
                OfflineCardAction(
                    card = BrowseCard(
                        kind = ItemKind.ALBUM,
                        title = albumName,
                        subtitle = "${rep.artistDisplay} • ${tracks.size} canciones",
                        videoId = rep.videoId,
                        browseId = rep.albumBrowseId,
                        playlistId = null,
                        thumbnailUrl = rep.thumbnailUrl,
                        durationText = null,
                        artistBrowseId = rep.artists.firstOrNull()?.browseId
                    ),
                    queueTracks = tracks,
                    startIndex = 0
                )
            }
        val recentDistinct = allTracks.filterNot { it.videoId in quickTopIds }.take(12)
        val albumAndRecentEntries = albumEntries + recentDistinct.mapIndexed { idx, tr ->
            OfflineCardAction(tr.toBrowseCard(), recentDistinct, idx)
        }
        if (albumAndRecentEntries.isNotEmpty()) {
            sections.add(
                OfflineSection(
                    title = if (albumEntries.isNotEmpty()) "Álbumes y recién descargadas" else "Recién descargadas",
                    category = HomeShelfCategory.ALBUMS_EXPLORE,
                    entries = albumAndRecentEntries,
                    isList = false
                )
            )
        }

        sections
    }

    val shouldLoadMore by remember(selectedTab, curTabState, showOfflineMode) {
        derivedStateOf {
            if (showOfflineMode) return@derivedStateOf false
            if (selectedTab != 0 && selectedTab != 1) return@derivedStateOf false
            val total = curTabState.layoutInfo.totalItemsCount
            val last = curTabState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore, AppScreenCache.homeContinuation, showOfflineMode) {
        if (!showOfflineMode && shouldLoadMore && !isLoadingMore && !isLoading && !AppScreenCache.homeContinuation.isNullOrBlank()) {
            loadMoreHome()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YtBlack)
    ) {
        // Brand Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_app_logo_full),
                contentDescription = "Rust Music",
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Rust Music",
                color = YtTextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenAccount) {
                if (accountInfo.signedIn && !accountInfo.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = accountInfo.avatarUrl,
                        contentDescription = "Cuenta",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = "Cuenta",
                        tint = if (accountInfo.signedIn) YtRed else YtTextPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        // 4 Organized Sub-Tabs (hidden when offline since offline Home shows unified smart sections)
        if (!showOfflineMode) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(HOME_SUB_TABS) { idx, label ->
                    AdaptiveFilterChip(
                        selected = selectedTab == idx,
                        onClick = {
                            selectedTab = idx
                            AppScreenCache.homeSelectedTab = idx
                        },
                        label = label
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        if (showOfflineMode) {
            val coverPalette = LocalCoverPalette.current
            val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null
            val bannerShape = androidx.compose.foundation.shape.RoundedCornerShape(if (isMatYou) 22.dp else 14.dp)
            val bannerMod = when {
                settings.visualStyle == VisualStyle.LIQUID_GLASS -> Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .liquidGlass(
                        enabled = true,
                        shape = bannerShape,
                        hazeState = null,
                        transparency = settings.liquidGlassTransparency,
                        elevated = false,
                        borderWidth = 0.85.dp
                    )
                isMatYou -> Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(bannerShape)
                    .background(coverPalette!!.primaryContainer.copy(alpha = 0.58f))
                    .border(1.dp, coverPalette.primaryAccent.copy(alpha = 0.28f), bannerShape)
                else -> Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(bannerShape)
                    .background(YtSurfaceVariant)
            }
            Row(
                modifier = bannerMod
                    .clickable(onClick = onOpenDownloadsPlaylist)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = if (isMatYou) coverPalette!!.primaryAccent else YtRed,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sin conexión",
                        color = YtTextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (offlineTracks.isNotEmpty()) {
                            "Mostrando ${offlineTracks.size} canciones descargadas • Se actualizará al reconectar"
                        } else {
                            "Descarga música para escucharla aquí sin internet"
                        },
                        color = YtTextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (offlineTracks.isNotEmpty()) {
                    IconButton(
                        onClick = { onPlayTracks(offlineTracks, 0, true) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Aleatorio offline",
                            tint = if (isMatYou) coverPalette!!.primaryAccent else YtTextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        when {
            showOfflineMode -> {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = {
                        NetworkMonitor.recheck()
                        if (NetworkMonitor.isOnline.value) {
                            AppScreenCache.isConfirmedOffline = false
                            loadAll(isPullRefresh = true)
                        } else {
                            val nextSeed = System.currentTimeMillis()
                            AppScreenCache.offlineShuffleSeed = nextSeed
                            offlineShuffleSeed = nextSeed
                        }
                    },
                    state = pullState,
                    indicator = {
                        AdaptivePullRefreshIndicator(
                            state = pullState,
                            isRefreshing = isRefreshing
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (offlineSections.isEmpty()) {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No tienes canciones descargadas todavía.\nCuando vuelvas a conectarte, podrás descargar música para escucharla aquí sin conexión.",
                                        color = YtTextSecondary,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 184.dp, top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            offlineSections.forEachIndexed { sIdx, sec ->
                                val shelfStyle = settings.homeShelfStyles[sec.category.key]
                                    ?: if (sec.isList) HomeShelfStyle.LIST_4_ROWS else sec.category.defaultStyle
                                val items = sec.entries.map { it.card }
                                val entryByCard = sec.entries.associateBy { "${it.card.title}|${it.card.videoId}|${it.card.subtitle}" }
                                item(key = "off_hdr_$sIdx") {
                                    Text(
                                        text = sec.title,
                                        color = YtTextPrimary,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp)
                                            .padding(top = if (sIdx == 0) 4.dp else 10.dp)
                                    )
                                }
                                item(key = "off_body_${sIdx}_${shelfStyle.name}_$offlineShuffleSeed") {
                                    if (shelfStyle == HomeShelfStyle.LIST_4_ROWS) {
                                        HorizontalFourRowShelf(
                                            items = items,
                                            currentVideoId = currentVideoId,
                                            onPlayTrack = { tr ->
                                                val match = sec.entries.firstOrNull { it.card.videoId == tr.videoId }
                                                if (match != null) {
                                                    onPlayTracks(match.queueTracks, match.startIndex, false)
                                                } else {
                                                    val idx = offlineTracks.indexOfFirst { it.videoId == tr.videoId }.coerceAtLeast(0)
                                                    onPlayTracks(offlineTracks, idx, false)
                                                }
                                            },
                                            onPlayNext = onPlayNext,
                                            onAddToQueue = onAddToQueue,
                                            onToggleLike = onToggleLike,
                                            onAddToPlaylist = onAddToPlaylist,
                                            onDownload = onDownloadTrack,
                                            onRemoveDownload = onRemoveDownload,
                                            onOpenArtist = onOpenArtist,
                                            onCardClick = { card ->
                                                val match = entryByCard["${card.title}|${card.videoId}|${card.subtitle}"]
                                                if (match != null) {
                                                    onPlayTracks(match.queueTracks, match.startIndex, false)
                                                }
                                            }
                                        )
                                    } else {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            itemsIndexed(
                                                items = sec.entries,
                                                key = { iIdx, entry -> "off_c_${sIdx}_${iIdx}_${entry.card.title}_${entry.card.videoId}" }
                                            ) { _, entry ->
                                                CarouselCardItem(
                                                    card = entry.card,
                                                    onClick = { onPlayTracks(entry.queueTracks, entry.startIndex, false) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            isLoading -> CenteredLoading()
            errorMsg != null -> ErrorStateBox(
                message = errorMsg!!,
                onRetry = { loadAll(isPullRefresh = false) }
            )
            else -> PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { loadAll(isPullRefresh = true) },
                state = pullState,
                indicator = {
                    AdaptivePullRefreshIndicator(
                        state = pullState,
                        isRefreshing = isRefreshing
                    )
                },
                modifier = Modifier.fillMaxSize()
            ) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val dur = settings.tabTransitionMs.coerceIn(0, 600)
                        if (dur == 0) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val dir = if (targetState >= initialState) 1 else -1
                            (fadeIn(tween(dur, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(dur, easing = FastOutSlowInEasing)) { dir * (it / 10) }) togetherWith
                                (fadeOut(tween((dur * 0.8f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing)) +
                                    slideOutHorizontally(tween(dur, easing = FastOutSlowInEasing)) { -dir * (it / 10) })
                        }
                    },
                    label = "homeSubTabAnim",
                    modifier = Modifier.fillMaxSize()
                ) { tabIdx ->
                    val shelvesForTab = remember(tabIdx, homeShelves, exploreShelves, mixShelf) {
                        classifyHomeTabShelves(tabIdx, homeShelves, exploreShelves, mixShelf)
                    }
                    val listState = tabListStates[tabIdx]
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 184.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (shelvesForTab.isEmpty()) {
                            item(key = "empty_$tabIdx") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Sin contenido en esta sección",
                                        color = YtTextPrimary.copy(alpha = 0.65f),
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                        shelvesForTab.forEachIndexed { sIdx, shelf ->
                            val category = classifyHomeShelfCategory(
                                title = shelf.title,
                                isList = shelf.isList || shelf.title == MIX_SHELF_TITLE,
                                isVideo = isVideoShelf(shelf)
                            )
                            val shelfStyle = settings.homeShelfStyles[category.key] ?: category.defaultStyle

                            if (shelf.title.isNotBlank()) {
                                item(
                                    key = "hdr_${tabIdx}_${sIdx}_${shelf.title}",
                                    contentType = "shelf_header"
                                ) {
                                    Text(
                                        text = shelf.title,
                                        color = YtTextPrimary,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp)
                                            .padding(top = if (sIdx == 0) 4.dp else 10.dp)
                                    )
                                }
                            }

                            item(
                                key = "body_${tabIdx}_${sIdx}_${shelf.title}_${shelfStyle.name}",
                                contentType = if (shelfStyle == HomeShelfStyle.LIST_4_ROWS) "four_row_shelf" else "carousel_row"
                            ) {
                                if (shelfStyle == HomeShelfStyle.LIST_4_ROWS) {
                                    HorizontalFourRowShelf(
                                        items = shelf.items,
                                        currentVideoId = currentVideoId,
                                        onPlayTrack = onPlayTrack,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onToggleLike = onToggleLike,
                                        onAddToPlaylist = onAddToPlaylist,
                                        onDownload = onDownloadTrack,
                                        onRemoveDownload = onRemoveDownload,
                                        onOpenArtist = onOpenArtist,
                                        onCardClick = ::handleCardClick
                                    )
                                } else {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            items = shelf.items,
                                            key = { iIdx, card -> "c_${tabIdx}_${sIdx}_${iIdx}_${card.videoId ?: card.browseId ?: card.title}" },
                                            contentType = { _, _ -> "carousel_card" }
                                        ) { _, card ->
                                            CarouselCardItem(
                                                card = card,
                                                onClick = { handleCardClick(card) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isLoadingMore && (tabIdx == 0 || tabIdx == 1)) {
                            item(key = "loading_more_$tabIdx") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = YtRed,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
