package com.ytmusic.rust.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ytmusic.rust.data.AppScreenCache
import com.ytmusic.rust.data.AppSettingsStore
import com.ytmusic.rust.data.LocalPerformanceProfile
import com.ytmusic.rust.data.VisualStyle
import com.ytmusic.rust.ui.components.AdaptiveFilterChip
import com.ytmusic.rust.ui.components.AdaptivePullRefreshIndicator
import com.ytmusic.rust.ui.components.CenteredLoading
import com.ytmusic.rust.ui.components.ErrorStateBox
import com.ytmusic.rust.ui.components.LocalTrackActionSheetLauncher
import com.ytmusic.rust.ui.components.TrackActionSheetRequest
import com.ytmusic.rust.ui.components.TrackRow
import com.ytmusic.rust.ui.components.liquidGlass
import com.ytmusic.rust.ui.components.offlineAwareCoverModel
import com.ytmusic.rust.ui.components.toTrack
import com.ytmusic.rust.ui.theme.LocalCoverPalette
import com.ytmusic.rust.ui.theme.LocalPlayerSettings
import com.ytmusic.rust.ui.theme.YtBlack
import com.ytmusic.rust.ui.theme.YtRed
import com.ytmusic.rust.ui.theme.YtSurfaceVariant
import com.ytmusic.rust.ui.theme.YtTextPrimary
import com.ytmusic.rust.ui.theme.YtTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.ytmusic_core.AccountInfo
import uniffi.ytmusic_core.BrowseCard
import uniffi.ytmusic_core.ItemKind
import uniffi.ytmusic_core.SearchFilter
import uniffi.ytmusic_core.Shelf
import uniffi.ytmusic_core.Track
import uniffi.ytmusic_core.YtMusicEngine

private val searchFilters = listOf(
    SearchFilter.ALL to "Todo",
    SearchFilter.SONGS to "Canciones",
    SearchFilter.VIDEOS to "Vídeos",
    SearchFilter.ALBUMS to "Álbumes",
    SearchFilter.ARTISTS to "Artistas",
    SearchFilter.PLAYLISTS to "Playlists"
)

private val popularFallbackTerms = listOf(
    "Bad Bunny",
    "The Weeknd",
    "Karol G",
    "Billie Eilish",
    "Feid",
    "Bruno Mars",
    "Sabrina Carpenter",
    "Daft Punk",
    "Rauw Alejandro",
    "Dua Lipa",
    "Arctic Monkeys",
    "Kendrick Lamar"
)

private val popularFallbackPlaceholders = popularFallbackTerms.map { "Buscar a $it…" }

private enum class SearchBodyMode {
    SUGGESTIONS,
    LOADING,
    ERROR,
    RECENT_HISTORY,
    RESULTS
}

private data class SuggestionEntry(
    val text: String,
    val fromHistory: Boolean
)

private fun cardIdentity(card: BrowseCard): String =
    card.videoId ?: card.browseId ?: "${card.kind}_${card.title.lowercase()}"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    engine: YtMusicEngine,
    accountInfo: AccountInfo,
    authVersion: Int,
    dynamicPlaceholderEnabled: Boolean,
    currentVideoId: String?,
    retapTick: Int = 0,
    onPlayTrack: (Track) -> Unit,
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
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current

    var query by remember { mutableStateOf(AppScreenCache.searchQuery) }
    var activeFilter by remember { mutableStateOf(AppScreenCache.searchFilter) }
    var submittedQuery by remember { mutableStateOf(AppScreenCache.searchSubmittedQuery) }
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    var remoteSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    val suggestionChannel = remember { Channel<String>(Channel.CONFLATED) }
    var history by remember { mutableStateOf(AppScreenCache.searchHistory) }
    var showAllHistory by remember { mutableStateOf(false) }
    var shelves by remember { mutableStateOf(AppScreenCache.searchShelves) }
    var isLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var searchRequestId by remember { mutableIntStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isFocused by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()

    var recommendations by remember {
        mutableStateOf(
            if (AppScreenCache.searchRecsAuthVersion == authVersion && AppScreenCache.searchRecommendations.isNotEmpty()) {
                AppScreenCache.searchRecommendations
            } else {
                popularFallbackTerms
            }
        )
    }

    var placeholderPool by remember {
        mutableStateOf(
            if (AppScreenCache.placeholdersAuthVersion == authVersion && AppScreenCache.dynamicPlaceholders.isNotEmpty()) {
                AppScreenCache.dynamicPlaceholders
            } else {
                popularFallbackPlaceholders
            }
        )
    }
    var placeholderIdx by remember { mutableIntStateOf(0) }

    fun syncCache() {
        AppScreenCache.searchQuery = query
        AppScreenCache.searchSubmittedQuery = submittedQuery
        AppScreenCache.searchFilter = activeFilter
        AppScreenCache.searchShelves = shelves
    }

    fun clearSearchState() {
        if (textToolbar.status == TextToolbarStatus.Shown) {
            runCatching { textToolbar.hide() }
        }
        query = ""
        submittedQuery = ""
        remoteSuggestions = emptyList()
        shelves = emptyList()
        AppScreenCache.searchCacheByFilter.clear()
        AppScreenCache.searchContinuationByFilter.clear()
        AppScreenCache.searchAllSongsFallbackContinuation = null
        AppScreenCache.searchAllSongsFallbackLoaded = false
        isRefreshing = false
        isLoadingMore = false
        errorMsg = null
        syncCache()
    }

    fun loadHistory() {
        scope.launch {
            val fetched = withContext(Dispatchers.IO) {
                runCatching { engine.getSearchHistory() }.getOrDefault(emptyList())
            }
            AppScreenCache.searchHistory = fetched
            history = fetched
        }
    }

    fun loadRecommendations(forceShuffle: Boolean = false) {
        scope.launch {
            if (forceShuffle && AppScreenCache.searchRecommendations.isNotEmpty()) {
                val shuffled = AppScreenCache.searchRecommendations.shuffled()
                AppScreenCache.searchRecommendations = shuffled
                recommendations = shuffled
                return@launch
            }
            val built = withContext(Dispatchers.IO) {
                val terms = linkedSetOf<String>()
                if (accountInfo.signedIn) {
                    val liked = AppScreenCache.libraryLiked
                        ?: runCatching { engine.getLikedTracks() }.getOrDefault(emptyList())
                    val hist = AppScreenCache.libraryHistory
                        ?: runCatching { engine.getPlayHistory(20u) }.getOrDefault(emptyList())
                    (liked.take(10) + hist.take(10)).shuffled().forEach { tr ->
                        val artist = tr.artists.firstOrNull()?.name
                            ?: tr.artistDisplay.split(",", "•").firstOrNull()?.trim().orEmpty()
                        if (artist.isNotBlank()) terms.add(artist.take(28))
                        if (tr.title.isNotBlank()) terms.add(tr.title.take(30))
                    }
                    AppScreenCache.homeShelves.orEmpty().flatMap { it.items }.shuffled().take(12).forEach { card ->
                        if (card.title.isNotBlank()) terms.add(card.title.take(28))
                    }
                } else {
                    val explore = AppScreenCache.exploreShelves
                        ?: runCatching { engine.getExplore().shelves }.getOrDefault(emptyList())
                            .also { if (it.isNotEmpty()) AppScreenCache.exploreShelves = it }
                    val source = explore.ifEmpty { AppScreenCache.homeShelves.orEmpty() }
                    source.flatMap { it.items }.shuffled().take(16).forEach { card ->
                        if (card.title.isNotBlank()) terms.add(card.title.take(28))
                    }
                }
                if (terms.size < 6) terms.addAll(popularFallbackTerms)
                terms.toList().shuffled().take(16)
            }
            AppScreenCache.searchRecommendations = built
            AppScreenCache.searchRecsAuthVersion = authVersion
            recommendations = built
        }
    }

    fun executeSearch(
        q: String,
        filter: SearchFilter,
        forceRefresh: Boolean = false,
        isPullRefresh: Boolean = false
    ) {
        val trimmed = q.trim()
        if (trimmed.isEmpty()) return
        val isNewQuery = trimmed != submittedQuery
        if (isNewQuery) {
            AppScreenCache.searchCacheByFilter.clear()
            AppScreenCache.searchContinuationByFilter.clear()
            AppScreenCache.searchAllSongsFallbackContinuation = null
            AppScreenCache.searchAllSongsFallbackLoaded = false
        }
        query = trimmed
        submittedQuery = trimmed
        activeFilter = filter
        remoteSuggestions = emptyList()
        isLoadingMore = false
        if (textToolbar.status == TextToolbarStatus.Shown) {
            runCatching { textToolbar.hide() }
        }
        focusManager.clearFocus(force = true)
        keyboard?.hide()

        if (!forceRefresh) {
            val cached = AppScreenCache.searchCacheByFilter[filter]
            if (cached != null) {
                searchRequestId++
                shelves = cached
                isLoading = false
                isRefreshing = false
                errorMsg = null
                syncCache()
                return
            }
        }

        val reqId = ++searchRequestId
        syncCache()
        scope.launch {
            if (isPullRefresh) isRefreshing = true else isLoading = true
            errorMsg = null
            val res = withContext(Dispatchers.IO) {
                runCatching { engine.search(trimmed, filter) }
            }
            res.onSuccess {
                if (submittedQuery == trimmed) {
                    AppScreenCache.searchCacheByFilter[filter] = it.shelves
                    AppScreenCache.searchContinuationByFilter[filter] = it.continuation
                    if (filter == SearchFilter.ALL) {
                        AppScreenCache.searchAllSongsFallbackLoaded = false
                        AppScreenCache.searchAllSongsFallbackContinuation = null
                    }
                }
                if (reqId == searchRequestId) {
                    shelves = it.shelves
                    isLoading = false
                    isRefreshing = false
                    syncCache()
                }
                loadHistory()
            }.onFailure { e ->
                if (reqId == searchRequestId) {
                    errorMsg = e.message ?: "Error al buscar"
                    isLoading = false
                    isRefreshing = false
                }
            }
        }
    }

    fun loadMoreResults(filter: SearchFilter) {
        if (isLoadingMore || isLoading || submittedQuery.isBlank()) return
        val curQuery = submittedQuery
        val reqId = searchRequestId

        if (filter == SearchFilter.ALL) {
            val primaryCont = AppScreenCache.searchContinuationByFilter[SearchFilter.ALL]
            if (!primaryCont.isNullOrBlank()) {
                isLoadingMore = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching { engine.searchContinuation(primaryCont) }.getOrNull()
                    }
                    if (reqId == searchRequestId && submittedQuery == curQuery && res != null) {
                        AppScreenCache.searchContinuationByFilter[SearchFilter.ALL] = res.continuation
                        val curList = AppScreenCache.searchCacheByFilter[SearchFilter.ALL] ?: shelves
                        val existingIds = curList.flatMap { it.items }.mapTo(HashSet(), ::cardIdentity)
                        val fresh = res.shelves.flatMap { it.items }.filter { existingIds.add(cardIdentity(it)) }
                        if (fresh.isNotEmpty()) {
                            val mutable = curList.toMutableList()
                            val moreIdx = mutable.indexOfLast { it.title == "Más canciones" }
                            if (moreIdx >= 0) {
                                val prev = mutable[moreIdx]
                                mutable[moreIdx] = prev.copy(items = prev.items + fresh)
                            } else {
                                mutable.add(Shelf(title = "Más canciones", items = fresh, isList = true))
                            }
                            AppScreenCache.searchCacheByFilter[SearchFilter.ALL] = mutable
                            if (activeFilter == SearchFilter.ALL) {
                                shelves = mutable
                                syncCache()
                            }
                        }
                    } else if (res == null) {
                        AppScreenCache.searchContinuationByFilter[SearchFilter.ALL] = null
                    }
                    isLoadingMore = false
                }
                return
            }

            val fallbackTok = AppScreenCache.searchAllSongsFallbackContinuation
            val alreadyLoaded = AppScreenCache.searchAllSongsFallbackLoaded
            if (alreadyLoaded && fallbackTok.isNullOrBlank()) return

            isLoadingMore = true
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    if (!alreadyLoaded) {
                        runCatching { engine.search(curQuery, SearchFilter.SONGS) }.getOrNull()
                    } else {
                        runCatching { engine.searchContinuation(fallbackTok!!) }.getOrNull()
                    }
                }
                if (reqId == searchRequestId && submittedQuery == curQuery && res != null) {
                    val curList = AppScreenCache.searchCacheByFilter[SearchFilter.ALL] ?: shelves
                    val existingIds = curList.flatMap { it.items }.mapTo(HashSet(), ::cardIdentity)
                    val fresh = res.shelves.flatMap { it.items }.filter { existingIds.add(cardIdentity(it)) }
                    AppScreenCache.searchAllSongsFallbackLoaded = true
                    AppScreenCache.searchAllSongsFallbackContinuation = res.continuation
                    if (fresh.isNotEmpty()) {
                        val updated = if (!alreadyLoaded) {
                            curList + Shelf(title = "Más canciones", items = fresh, isList = true)
                        } else {
                            val mutable = curList.toMutableList()
                            val lastIdx = mutable.lastIndex
                            if (lastIdx >= 0 && mutable[lastIdx].title == "Más canciones") {
                                val last = mutable[lastIdx]
                                mutable[lastIdx] = last.copy(items = last.items + fresh)
                            } else {
                                mutable.add(Shelf(title = "Más canciones", items = fresh, isList = true))
                            }
                            mutable
                        }
                        AppScreenCache.searchCacheByFilter[SearchFilter.ALL] = updated
                        if (activeFilter == SearchFilter.ALL) {
                            shelves = updated
                            syncCache()
                        }
                    }
                }
                isLoadingMore = false
            }
            return
        }

        val token = AppScreenCache.searchContinuationByFilter[filter]
        if (token.isNullOrBlank()) return
        isLoadingMore = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { engine.searchContinuation(token) }.getOrNull()
            }
            if (reqId == searchRequestId && submittedQuery == curQuery && res != null) {
                AppScreenCache.searchContinuationByFilter[filter] = res.continuation
                val curList = AppScreenCache.searchCacheByFilter[filter] ?: shelves
                val existingIds = curList.flatMap { it.items }.mapTo(HashSet(), ::cardIdentity)
                val fresh = res.shelves.flatMap { it.items }.filter { existingIds.add(cardIdentity(it)) }
                if (fresh.isNotEmpty()) {
                    val updated = if (curList.isNotEmpty()) {
                        val mutable = curList.toMutableList()
                        val lastIdx = mutable.lastIndex
                        val last = mutable[lastIdx]
                        mutable[lastIdx] = last.copy(items = last.items + fresh)
                        mutable
                    } else {
                        listOf(Shelf(title = "", items = fresh, isList = true))
                    }
                    AppScreenCache.searchCacheByFilter[filter] = updated
                    if (activeFilter == filter) {
                        shelves = updated
                        syncCache()
                    }
                }
            } else if (res == null) {
                AppScreenCache.searchContinuationByFilter[filter] = null
            }
            isLoadingMore = false
        }
    }

    LaunchedEffect(Unit) {
        if (AppScreenCache.searchSubmittedQuery.isNotEmpty() && AppScreenCache.searchShelves.isNotEmpty()) {
            AppScreenCache.searchCacheByFilter.putIfAbsent(
                AppScreenCache.searchFilter,
                AppScreenCache.searchShelves
            )
        }
        loadHistory()
    }

    LaunchedEffect(authVersion) {
        if (AppScreenCache.searchRecsAuthVersion != authVersion || AppScreenCache.searchRecommendations.isEmpty()) {
            loadRecommendations(forceShuffle = false)
        }
    }

    // Re-tapping Search clears the active query so user can start fresh cleanly
    var handledRetap by remember { mutableIntStateOf(retapTick) }
    LaunchedEffect(retapTick) {
        if (retapTick > handledRetap) {
            handledRetap = retapTick
            clearSearchState()
        }
    }

    // Build personalized (signed-in) or trending (signed-out) rotating placeholders
    LaunchedEffect(dynamicPlaceholderEnabled, authVersion) {
        if (!dynamicPlaceholderEnabled) return@LaunchedEffect
        if (AppScreenCache.placeholdersAuthVersion == authVersion && AppScreenCache.dynamicPlaceholders.isNotEmpty()) {
            placeholderPool = AppScreenCache.dynamicPlaceholders
            return@LaunchedEffect
        }
        val built = withContext(Dispatchers.IO) {
            val items = linkedSetOf<String>()
            if (accountInfo.signedIn) {
                val liked = AppScreenCache.libraryLiked
                    ?: runCatching { engine.getLikedTracks() }.getOrDefault(emptyList())
                val hist = AppScreenCache.libraryHistory
                    ?: runCatching { engine.getPlayHistory(20u) }.getOrDefault(emptyList())
                (liked.take(8) + hist.take(8)).shuffled().forEach { tr ->
                    if (tr.title.isNotBlank()) items.add("Buscar «${tr.title.take(26)}»…")
                    val artist = tr.artists.firstOrNull()?.name ?: tr.artistDisplay.split(",", "•").firstOrNull()?.trim().orEmpty()
                    if (artist.isNotBlank()) items.add("Buscar a ${artist.take(24)}…")
                    val album = tr.albumTitle.orEmpty()
                    if (album.isNotBlank()) items.add("Álbum ${album.take(24)}…")
                }
            } else {
                val explore = AppScreenCache.exploreShelves
                    ?: runCatching { engine.getExplore().shelves }.getOrDefault(emptyList())
                        .also { if (it.isNotEmpty()) AppScreenCache.exploreShelves = it }
                val source = explore.ifEmpty { AppScreenCache.homeShelves.orEmpty() }
                source.flatMap { it.items }.shuffled().take(16).forEach { card ->
                    when (card.kind) {
                        ItemKind.ARTIST -> if (card.title.isNotBlank()) items.add("Buscar a ${card.title.take(24)}…")
                        ItemKind.ALBUM -> if (card.title.isNotBlank()) items.add("Álbum ${card.title.take(24)}…")
                        else -> if (card.title.isNotBlank()) items.add("Buscar «${card.title.take(24)}»…")
                    }
                }
            }
            if (items.size < 4) items.addAll(popularFallbackPlaceholders)
            items.toList().shuffled().take(16)
        }
        AppScreenCache.dynamicPlaceholders = built
        AppScreenCache.placeholdersAuthVersion = authVersion
        placeholderPool = built
        placeholderIdx = 0
    }

    val perf = LocalPerformanceProfile.current
    LaunchedEffect(dynamicPlaceholderEnabled, query, placeholderPool, perf.reducedEffects) {
        if (!dynamicPlaceholderEnabled || perf.reducedEffects || query.isNotEmpty() || placeholderPool.size <= 1) return@LaunchedEffect
        while (isActive) {
            delay(3_500L)
            placeholderIdx = (placeholderIdx + 1) % placeholderPool.size
        }
    }

    // Clear immediately when query becomes empty; otherwise push into non-cancelling throttle-latest worker
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            remoteSuggestions = emptyList()
            submittedQuery = ""
            shelves = emptyList()
            AppScreenCache.searchCacheByFilter.clear()
            AppScreenCache.searchContinuationByFilter.clear()
            AppScreenCache.searchAllSongsFallbackContinuation = null
            AppScreenCache.searchAllSongsFallbackLoaded = false
            isRefreshing = false
            isLoadingMore = false
            syncCache()
            return@LaunchedEffect
        }
        if (q == submittedQuery) return@LaunchedEffect
        suggestionChannel.trySend(q)
    }

    // Non-cancelling live suggestions loop: requests finish mid-typing and chain immediately to latest text
    LaunchedEffect(Unit) {
        var lastFetched = ""
        for (first in suggestionChannel) {
            delay(35L)
            var latest = first
            while (true) {
                val next = suggestionChannel.tryReceive().getOrNull() ?: break
                latest = next
            }
            if (latest.isEmpty() || latest == submittedQuery || latest == lastFetched) continue
            lastFetched = latest
            val fetched = withContext(Dispatchers.IO) {
                runCatching { engine.getSearchSuggestions(latest) }.getOrDefault(emptyList())
            }
            val currentTrim = query.trim()
            if (currentTrim.isNotEmpty() && currentTrim != submittedQuery) {
                remoteSuggestions = fetched
            }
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

    val isSearchActive = isFocused || query.isNotEmpty()
    val barPadH by animateDpAsState(
        targetValue = if (isSearchActive) 12.dp else 16.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "searchBarPadH"
    )

    val currentPlaceholder = if (dynamicPlaceholderEnabled && placeholderPool.isNotEmpty()) {
        placeholderPool[placeholderIdx % placeholderPool.size]
    } else {
        "Buscar canciones, artistas, álbumes…"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YtBlack)
    ) {
        // Stable-height Search Input (no vertical height shift while typing)
        val isGlass = settings.visualStyle == VisualStyle.LIQUID_GLASS
        val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null
        val fieldShape = if (isMatYou) CircleShape else RoundedCornerShape(28.dp)
        val fieldOuterMod = if (isGlass) {
            Modifier
                .fillMaxWidth()
                .liquidGlass(
                    enabled = true,
                    shape = fieldShape,
                    hazeState = null,
                    transparency = settings.liquidGlassTransparency,
                    elevated = isFocused,
                    borderWidth = if (isFocused) 1.05.dp else 0.75.dp
                )
        } else {
            Modifier.fillMaxWidth()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = barPadH, vertical = 10.dp)
        ) {
            Box(modifier = fieldOuterMod) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    AppScreenCache.searchQuery = it
                    if (it.trim() != submittedQuery) {
                        errorMsg = null
                    }
                },
                placeholder = {
                    AnimatedContent(
                        targetState = currentPlaceholder,
                        transitionSpec = {
                            (slideInVertically(tween(360)) { it / 2 } + fadeIn(tween(320))) togetherWith
                                (slideOutVertically(tween(260)) { -it / 2 } + fadeOut(tween(220)))
                        },
                        label = "searchPlaceholderAnim"
                    ) { text ->
                        Text(
                            text = text,
                            color = YtTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = YtTextSecondary) },
                trailingIcon = {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = query.isNotEmpty(),
                            enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.8f),
                            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.8f)
                        ) {
                            IconButton(
                                onClick = { clearSearchState() },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Filled.Close, null, tint = YtTextSecondary)
                            }
                        }
                    }
                },
                singleLine = true,
                shape = fieldShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = when {
                        isGlass -> Color.Transparent
                        isMatYou -> coverPalette!!.primaryContainer.copy(alpha = 0.58f)
                        else -> YtSurfaceVariant
                    },
                    unfocusedContainerColor = when {
                        isGlass -> Color.Transparent
                        isMatYou -> coverPalette!!.primaryContainer.copy(alpha = 0.36f)
                        else -> YtSurfaceVariant
                    },
                    focusedBorderColor = if (isMatYou) coverPalette!!.primaryAccent.copy(alpha = 0.65f) else Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = YtTextPrimary,
                    unfocusedTextColor = YtTextPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { executeSearch(query, activeFilter) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        isFocused = it.isFocused
                        if (!it.isFocused && textToolbar.status == TextToolbarStatus.Shown) {
                            runCatching { textToolbar.hide() }
                        }
                    }
            )
            }
        }

        val trimmedQuery = query.trim()
        val isTypingNewQuery = trimmedQuery.isNotEmpty() && trimmedQuery != submittedQuery

        AnimatedVisibility(
            visible = submittedQuery.isNotEmpty() && !isTypingNewQuery,
            enter = expandVertically(tween(220)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                items(searchFilters) { (filter, label) ->
                    AdaptiveFilterChip(
                        selected = activeFilter == filter,
                        onClick = {
                            activeFilter = filter
                            executeSearch(submittedQuery, filter)
                        },
                        label = label
                    )
                }
            }
        }

        val livePredictions = remember(trimmedQuery, remoteSuggestions, history, recommendations) {
            if (trimmedQuery.isEmpty()) {
                emptyList()
            } else {
                val lowerQ = trimmedQuery.lowercase()
                val seen = HashSet<String>()
                val merged = ArrayList<SuggestionEntry>(12)
                fun addUnique(s: String, fromHistory: Boolean) {
                    val clean = s.trim()
                    if (clean.isNotEmpty() && seen.add(clean.lowercase()) && merged.size < 12) {
                        merged.add(SuggestionEntry(clean, fromHistory))
                    }
                }
                history.filter { it.startsWith(trimmedQuery, ignoreCase = true) }
                    .forEach { addUnique(it, fromHistory = true) }
                remoteSuggestions.filter { it.startsWith(trimmedQuery, ignoreCase = true) }
                    .forEach { addUnique(it, fromHistory = false) }
                history.filter { it.contains(trimmedQuery, ignoreCase = true) }
                    .forEach { addUnique(it, fromHistory = true) }
                remoteSuggestions.filter { it.lowercase().contains(lowerQ) }
                    .forEach { addUnique(it, fromHistory = false) }
                recommendations.filter { it.contains(trimmedQuery, ignoreCase = true) }
                    .forEach { addUnique(it, fromHistory = false) }
                // Keep direct typed query available at top when waiting on remote suggestions so view never jumps modes
                if (merged.isEmpty()) {
                    addUnique(trimmedQuery, fromHistory = false)
                }
                merged
            }
        }

        val bodyMode = when {
            isTypingNewQuery -> SearchBodyMode.SUGGESTIONS
            isLoading -> SearchBodyMode.LOADING
            errorMsg != null -> SearchBodyMode.ERROR
            submittedQuery.isEmpty() -> SearchBodyMode.RECENT_HISTORY
            else -> SearchBodyMode.RESULTS
        }

        val suggestionsListState = rememberLazyListState()
        LaunchedEffect(trimmedQuery) {
            if (isTypingNewQuery &&
                (suggestionsListState.firstVisibleItemIndex > 0 ||
                    suggestionsListState.firstVisibleItemScrollOffset > 0)
            ) {
                suggestionsListState.scrollToItem(0)
            }
        }

        AnimatedContent(
            targetState = bodyMode,
            transitionSpec = {
                if (targetState == SearchBodyMode.SUGGESTIONS || initialState == SearchBodyMode.SUGGESTIONS) {
                    fadeIn(tween(130)) togetherWith fadeOut(tween(90))
                } else {
                    (fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 22 }) togetherWith
                        fadeOut(tween(130))
                }
            },
            label = "searchBodyAnim",
            modifier = Modifier.weight(1f)
        ) { mode ->
            when (mode) {
                SearchBodyMode.SUGGESTIONS -> LazyColumn(
                    state = suggestionsListState,
                    contentPadding = PaddingValues(bottom = 184.dp)
                ) {
                    itemsIndexed(
                        items = livePredictions,
                        key = { idx, _ -> "sug_slot_$idx" }
                    ) { _, entry ->
                        val sug = entry.text
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { executeSearch(sug, activeFilter) }
                                .padding(start = 16.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (entry.fromHistory) Icons.Filled.History else Icons.Filled.Search,
                                contentDescription = null,
                                tint = YtTextSecondary
                            )
                            Spacer(Modifier.width(16.dp))
                            val primaryTextCol = YtTextPrimary
                            val secondaryTextCol = YtTextSecondary
                            val highlighted = remember(sug, trimmedQuery, primaryTextCol, secondaryTextCol) {
                                buildAnnotatedString {
                                    val idx = if (trimmedQuery.isNotEmpty()) {
                                        sug.lowercase().indexOf(trimmedQuery.lowercase())
                                    } else -1
                                    if (idx >= 0) {
                                        val end = (idx + trimmedQuery.length).coerceAtMost(sug.length)
                                        withStyle(SpanStyle(color = secondaryTextCol)) {
                                            append(sug.substring(0, idx))
                                        }
                                        withStyle(SpanStyle(color = primaryTextCol, fontWeight = FontWeight.SemiBold)) {
                                            append(sug.substring(idx, end))
                                        }
                                        withStyle(SpanStyle(color = secondaryTextCol)) {
                                            append(sug.substring(end))
                                        }
                                    } else {
                                        withStyle(SpanStyle(color = primaryTextCol)) {
                                            append(sug)
                                        }
                                    }
                                }
                            }
                            Text(
                                text = highlighted,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                query = sug
                                AppScreenCache.searchQuery = sug
                            }) {
                                Icon(
                                    Icons.Filled.NorthWest,
                                    contentDescription = "Usar sugerencia",
                                    tint = YtTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                SearchBodyMode.LOADING -> CenteredLoading()
                SearchBodyMode.ERROR -> ErrorStateBox(
                    message = errorMsg ?: "Error al buscar",
                    onRetry = { executeSearch(submittedQuery, activeFilter) }
                )
                SearchBodyMode.RECENT_HISTORY -> {
                    val historyListState = rememberLazyListState()
                    var snappedHistoryTop by remember { mutableStateOf(history.isNotEmpty()) }
                    LaunchedEffect(history.size) {
                        if (!snappedHistoryTop && history.isNotEmpty()) {
                            snappedHistoryTop = true
                            if (!historyListState.isScrollInProgress && historyListState.firstVisibleItemIndex > 0) {
                                historyListState.scrollToItem(0)
                            }
                        }
                    }
                    val recentLimit = settings.recentSearchesLimit.coerceIn(2, 15)
                    val displayedHistory = if (showAllHistory) history else history.take(recentLimit)
                    val compactRecs = recommendations.take(6)
                    LazyColumn(
                        state = historyListState,
                        contentPadding = PaddingValues(bottom = 184.dp)
                    ) {
                        if (history.isNotEmpty()) {
                            item(key = "hist_hdr") {
                                Text(
                                    text = "Búsquedas recientes",
                                    color = YtTextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            items(displayedHistory, key = { "h_$it" }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem()
                                        .clickable { executeSearch(item, activeFilter) }
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.History, null, tint = YtTextSecondary, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(14.dp))
                                    Text(
                                        item,
                                        color = YtTextPrimary,
                                        fontSize = 14.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { engine.deleteSearchQuery(item) }
                                                loadHistory()
                                            }
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, null, tint = YtTextSecondary, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                            if (history.size > recentLimit) {
                                item(key = "hist_toggle") {
                                    Text(
                                        text = if (showAllHistory) "Mostrar menos" else "Ver todo el historial (${history.size})",
                                        color = YtRed,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clickable { showAllHistory = !showAllHistory }
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        if (compactRecs.isNotEmpty()) {
                            item(key = "recs_hdr") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (accountInfo.signedIn) "Recomendaciones para ti" else "Búsquedas populares",
                                        color = YtTextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { loadRecommendations(forceShuffle = true) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = "Renovar",
                                            tint = YtTextSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                            item(key = "recs_chips") {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    compactRecs.forEach { term ->
                                        AdaptiveFilterChip(
                                            selected = false,
                                            onClick = { executeSearch(term, activeFilter) },
                                            label = term,
                                            leadingIcon = Icons.Filled.Search
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                SearchBodyMode.RESULTS -> {
                    val filterOrder = remember {
                        searchFilters.mapIndexed { idx, (f, _) -> f to idx }.toMap()
                    }
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = {
                            executeSearch(
                                submittedQuery,
                                activeFilter,
                                forceRefresh = true,
                                isPullRefresh = true
                            )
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
                        AnimatedContent(
                            targetState = activeFilter,
                            transitionSpec = {
                                val dur = AppSettingsStore.current.tabTransitionMs.coerceIn(0, 600)
                                if (dur == 0) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val dir = if ((filterOrder[targetState] ?: 0) >= (filterOrder[initialState] ?: 0)) 1 else -1
                                    (fadeIn(tween(dur, easing = FastOutSlowInEasing)) +
                                        slideInHorizontally(tween(dur, easing = FastOutSlowInEasing)) { dir * (it / 10) }) togetherWith
                                        (fadeOut(tween((dur * 0.8f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing)) +
                                            slideOutHorizontally(tween(dur, easing = FastOutSlowInEasing)) { -dir * (it / 10) })
                                }
                            },
                            label = "searchFilterResultsAnim",
                            modifier = Modifier.fillMaxSize()
                        ) { filter ->
                            val displayShelves = AppScreenCache.searchCacheByFilter[filter] ?: shelves
                            val resultsListState = rememberLazyListState()
                            val shouldLoadMore by remember(filter, resultsListState) {
                                derivedStateOf {
                                    val total = resultsListState.layoutInfo.totalItemsCount
                                    val last = resultsListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                    total > 0 && last >= total - 5
                                }
                            }
                            LaunchedEffect(shouldLoadMore, filter, submittedQuery) {
                                if (shouldLoadMore && filter == activeFilter && !isLoadingMore && !isLoading) {
                                    loadMoreResults(filter)
                                }
                            }

                            LazyColumn(
                                state = resultsListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 184.dp)
                            ) {
                                if (displayShelves.isEmpty()) {
                                    item(key = "search_empty_${filter.name}") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 56.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "No se encontraron resultados para «$submittedQuery».",
                                                color = YtTextSecondary,
                                                fontSize = 15.sp
                                            )
                                        }
                                    }
                                }
                                displayShelves.forEachIndexed { sIdx, shelf ->
                                    val lowerTitle = shelf.title.trim().lowercase()
                                    val isTopResultShelf = filter == SearchFilter.ALL && sIdx == 0 && (
                                        lowerTitle.contains("resultado principal") ||
                                            lowerTitle.contains("top result") ||
                                            lowerTitle.contains("mejor resultado")
                                        )
                                    val targetFilterForShelf = if (filter == SearchFilter.ALL && !isTopResultShelf) {
                                        when {
                                            lowerTitle == "canciones" || lowerTitle == "songs" -> SearchFilter.SONGS
                                            lowerTitle.contains("álbum") || lowerTitle.contains("album") -> SearchFilter.ALBUMS
                                            lowerTitle.contains("artista") || lowerTitle.contains("artist") -> SearchFilter.ARTISTS
                                            lowerTitle.contains("vídeo") || lowerTitle.contains("video") -> SearchFilter.VIDEOS
                                            lowerTitle.contains("playlist") || lowerTitle.contains("lista") -> SearchFilter.PLAYLISTS
                                            else -> null
                                        }
                                    } else null

                                    if (shelf.title.isNotBlank()) {
                                        item(key = "shdr_${filter.name}_${sIdx}_${shelf.title}", contentType = "shelf_header") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = shelf.title,
                                                    color = YtTextPrimary,
                                                    fontSize = 18.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (targetFilterForShelf != null) {
                                                    Row(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .clickable {
                                                                activeFilter = targetFilterForShelf
                                                                executeSearch(submittedQuery, targetFilterForShelf)
                                                            }
                                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "Ver todo",
                                                            color = YtRed,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Icon(
                                                            imageVector = Icons.Filled.ChevronRight,
                                                            contentDescription = null,
                                                            tint = YtRed,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    itemsIndexed(
                                        items = shelf.items,
                                        key = { iIdx, c -> "s_${filter.name}_${sIdx}_${iIdx}_${cardIdentity(c)}" },
                                        contentType = { iIdx, c ->
                                            when {
                                                isTopResultShelf && iIdx == 0 -> "top_result_card"
                                                c.kind == ItemKind.SONG || c.kind == ItemKind.VIDEO -> "track_row"
                                                else -> "entity_row"
                                            }
                                        }
                                    ) { iIdx, card ->
                                        val tr = remember(card) { card.toTrack() }
                                        if (isTopResultShelf && iIdx == 0) {
                                            SearchTopResultCard(
                                                card = card,
                                                track = tr,
                                                isPlaying = tr != null && tr.videoId == currentVideoId,
                                                onClick = { handleCardClick(card) },
                                                onPlayNext = tr?.let { t -> { onPlayNext(t) } },
                                                onAddToQueue = tr?.let { t -> { onAddToQueue(t) } },
                                                onToggleLike = tr?.let { t -> { onToggleLike(t) } },
                                                onAddToPlaylist = tr?.let { t -> { onAddToPlaylist(t) } },
                                                onDownload = tr?.let { t -> { onDownloadTrack(t) } },
                                                onRemoveDownload = tr?.let { t -> { onRemoveDownload(t.videoId) } },
                                                onOpenArtist = onOpenArtist,
                                                onOpenAlbum = onOpenAlbum
                                            )
                                        } else if ((card.kind == ItemKind.SONG || card.kind == ItemKind.VIDEO) && tr != null) {
                                            TrackRow(
                                                track = tr,
                                                isPlaying = tr.videoId == currentVideoId,
                                                onClick = { onPlayTrack(tr) },
                                                onPlayNext = { onPlayNext(tr) },
                                                onAddToQueue = { onAddToQueue(tr) },
                                                onToggleLike = { onToggleLike(tr) },
                                                onAddToPlaylist = { onAddToPlaylist(tr) },
                                                onDownload = { onDownloadTrack(tr) },
                                                onRemoveDownload = { onRemoveDownload(tr.videoId) },
                                                onOpenArtist = onOpenArtist,
                                                onOpenAlbum = onOpenAlbum
                                            )
                                        } else {
                                            SearchEntityRow(card = card, onClick = { handleCardClick(card) })
                                        }
                                    }
                                }
                                if (isLoadingMore && filter == activeFilter) {
                                    item(key = "search_loading_more_${filter.name}") {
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
    }
}

@Composable
private fun SearchTopResultCard(
    card: BrowseCard,
    track: Track?,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onToggleLike: (() -> Unit)?,
    onAddToPlaylist: (() -> Unit)?,
    onDownload: (() -> Unit)? = null,
    onRemoveDownload: (() -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null
) {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    val sheetLauncher = LocalTrackActionSheetLauncher.current
    val isGlass = settings.visualStyle == VisualStyle.LIQUID_GLASS
    val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null
    val isArtist = card.kind == ItemKind.ARTIST
    val cardShape = RoundedCornerShape(if (isMatYou) 26.dp else 18.dp)

    val kindLabel = when (card.kind) {
        ItemKind.SONG -> "Canción"
        ItemKind.VIDEO -> "Vídeo"
        ItemKind.ALBUM -> "Álbum"
        ItemKind.ARTIST -> "Artista"
        ItemKind.PLAYLIST -> "Playlist"
    }

    val containerMod = when {
        isGlass -> Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .liquidGlass(
                enabled = true,
                shape = cardShape,
                hazeState = null,
                transparency = settings.liquidGlassTransparency,
                elevated = true,
                borderWidth = 0.9.dp
            )
        isMatYou -> Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(cardShape)
            .background(coverPalette!!.primaryContainer.copy(alpha = 0.50f))
            .border(1.dp, coverPalette.primaryAccent.copy(alpha = 0.25f), cardShape)
        else -> Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(cardShape)
            .background(YtSurfaceVariant)
    }

    Row(
        modifier = containerMod
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val topCoverModel = offlineAwareCoverModel(track?.videoId, card.thumbnailUrl)
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(
                    when {
                        isArtist -> CircleShape
                        isMatYou -> RoundedCornerShape(20.dp)
                        else -> RoundedCornerShape(12.dp)
                    }
                )
                .background(YtSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (topCoverModel != null && topCoverModel.toString().isNotBlank()) {
                AsyncImage(
                    model = topCoverModel,
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Filled.MusicNote, null, tint = YtTextSecondary, modifier = Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(YtRed.copy(alpha = 0.18f))
                    .padding(horizontal = 9.dp, vertical = 2.dp)
            ) {
                Text(
                    text = kindLabel,
                    color = YtRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = card.title,
                color = if (isPlaying) YtRed else YtTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val displaySub = buildString {
                if (track != null && track.artistDisplay.isNotBlank()) {
                    append(track.artistDisplay)
                    if (!track.durationText.isNullOrBlank()) {
                        append(" • ")
                        append(track.durationText)
                    }
                } else if (card.subtitle.isNotBlank()) {
                    append(card.subtitle)
                }
            }
            if (displaySub.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = displaySub,
                    color = YtTextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (track != null && (card.kind == ItemKind.SONG || card.kind == ItemKind.VIDEO)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(YtRed)
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Reproducir",
                        tint = if (isMatYou) coverPalette!!.onPrimary else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (sheetLauncher != null) {
                    IconButton(
                        onClick = {
                            sheetLauncher(
                                TrackActionSheetRequest(
                                    track = track,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onToggleLike = onToggleLike,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onDownload = onDownload,
                                    onRemoveDownload = onRemoveDownload,
                                    onOpenArtist = onOpenArtist,
                                    onOpenAlbum = onOpenAlbum
                                )
                            )
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Opciones",
                            tint = YtTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        } else {
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = YtTextSecondary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun SearchEntityRow(card: BrowseCard, onClick: () -> Unit) {
    val isArtist = card.kind == ItemKind.ARTIST
    val isMatYou = LocalPlayerSettings.current.visualStyle == VisualStyle.MATERIAL_YOU
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(
                    when {
                        isArtist -> CircleShape
                        isMatYou -> RoundedCornerShape(18.dp)
                        else -> RoundedCornerShape(8.dp)
                    }
                )
                .background(YtSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!card.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = card.thumbnailUrl,
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(54.dp)
                )
            } else {
                Icon(Icons.Filled.MusicNote, null, tint = YtTextSecondary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = card.title,
                color = YtTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (card.subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = card.subtitle,
                    color = YtTextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = YtTextSecondary.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}
