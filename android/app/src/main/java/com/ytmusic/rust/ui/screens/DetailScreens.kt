package com.ytmusic.rust.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ytmusic.rust.data.VisualStyle
import com.ytmusic.rust.playback.TrackDownloadManager
import com.ytmusic.rust.ui.components.AdaptiveActionButton
import com.ytmusic.rust.ui.components.AdaptiveInTreeDialog
import com.ytmusic.rust.ui.components.CarouselCardItem
import com.ytmusic.rust.ui.components.CenteredLoading
import com.ytmusic.rust.ui.components.ErrorStateBox
import com.ytmusic.rust.ui.components.TrackRow
import com.ytmusic.rust.ui.components.liquidGlass
import com.ytmusic.rust.ui.components.offlineAwareCoverModel
import com.ytmusic.rust.ui.components.toTrack
import com.ytmusic.rust.ui.theme.CoverColorPalette
import com.ytmusic.rust.ui.theme.LocalCoverPalette
import com.ytmusic.rust.ui.theme.LocalPlayerSettings
import com.ytmusic.rust.ui.theme.YtBlack
import com.ytmusic.rust.ui.theme.YtRed
import com.ytmusic.rust.ui.theme.YtSurfaceVariant
import com.ytmusic.rust.ui.theme.YtTextPrimary
import com.ytmusic.rust.ui.theme.YtTextSecondary
import com.ytmusic.rust.ui.theme.extractCoverPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import uniffi.ytmusic_core.AlbumDetail
import uniffi.ytmusic_core.ArtistDetail
import uniffi.ytmusic_core.DownloadOrigin
import uniffi.ytmusic_core.ItemKind
import uniffi.ytmusic_core.PlaylistDetail
import uniffi.ytmusic_core.Track
import uniffi.ytmusic_core.YtMusicEngine

@Composable
fun AlbumDetailScreen(
    engine: YtMusicEngine,
    browseId: String,
    currentVideoId: String?,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onDownloadTracks: (List<Track>) -> Unit = {},
    onRemoveDownload: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = LocalPlayerSettings.current
    var album by remember { mutableStateOf<AlbumDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var detailPalette by remember { mutableStateOf<CoverColorPalette?>(null) }

    fun load() {
        scope.launch {
            isLoading = true
            errorMsg = null
            withContext(Dispatchers.IO) { runCatching { engine.getAlbum(browseId) } }
                .onSuccess { album = it; isLoading = false }
                .onFailure { errorMsg = it.message ?: "Error al cargar álbum"; isLoading = false }
        }
    }

    LaunchedEffect(browseId) { load() }
    LaunchedEffect(album?.thumbnailUrl) {
        detailPalette = extractCoverPalette(context, album?.thumbnailUrl)
    }

    Box(modifier = Modifier.fillMaxSize().background(YtBlack)) {
        DetailTopAuraBackdrop(auraColor = detailPalette?.primaryAccent)
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(top = 56.dp)) { CenteredLoading() }
            errorMsg != null -> Box(Modifier.fillMaxSize().padding(top = 56.dp)) { ErrorStateBox(errorMsg!!, onRetry = { load() }) }
            album != null -> {
                val a = album!!
                LazyColumn(contentPadding = PaddingValues(top = 52.dp, bottom = 160.dp)) {
                    item {
                        DetailHeader(
                            title = a.title,
                            subtitle = buildString {
                                if (a.artistName.isNotBlank()) append(a.artistName)
                                if (!a.year.isNullOrBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(a.year)
                                }
                            },
                            thumbnailUrl = a.thumbnailUrl,
                            circular = false,
                            onSubtitleClick = a.artistBrowseId?.let { id -> { onOpenArtist(id) } },
                            onPlayAll = { if (a.tracks.isNotEmpty()) onPlayTracks(a.tracks, 0, false) },
                            onShuffleAll = { if (a.tracks.isNotEmpty()) onPlayTracks(a.tracks, 0, true) },
                            onDownloadAll = if (settings.downloadsEnabled && a.tracks.isNotEmpty()) {
                                { onDownloadTracks(a.tracks) }
                            } else null
                        )
                    }
                    itemsIndexed(
                        items = a.tracks,
                        key = { idx, t -> "alb_${idx}_${t.videoId}" },
                        contentType = { _, _ -> "track_row" }
                    ) { idx, track ->
                        TrackRow(
                            track = track,
                            indexNumber = idx + 1,
                            isPlaying = track.videoId == currentVideoId,
                            onClick = { onPlayTracks(a.tracks, idx, false) },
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
        DetailFloatingBackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart))
    }
}

@Composable
fun ArtistDetailScreen(
    engine: YtMusicEngine,
    browseId: String,
    currentVideoId: String?,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var artist by remember { mutableStateOf<ArtistDetail?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var detailPalette by remember { mutableStateOf<CoverColorPalette?>(null) }

    fun load() {
        scope.launch {
            isLoading = true
            errorMsg = null
            withContext(Dispatchers.IO) { runCatching { engine.getArtist(browseId) } }
                .onSuccess { artist = it; isLoading = false }
                .onFailure { errorMsg = it.message ?: "Error al cargar artista"; isLoading = false }
        }
    }

    LaunchedEffect(browseId) { load() }
    LaunchedEffect(artist?.thumbnailUrl) {
        detailPalette = extractCoverPalette(context, artist?.thumbnailUrl)
    }

    Box(modifier = Modifier.fillMaxSize().background(YtBlack)) {
        DetailTopAuraBackdrop(auraColor = detailPalette?.primaryAccent)
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(top = 56.dp)) { CenteredLoading() }
            errorMsg != null -> Box(Modifier.fillMaxSize().padding(top = 56.dp)) { ErrorStateBox(errorMsg!!, onRetry = { load() }) }
            artist != null -> {
                val ar = artist!!
                LazyColumn(contentPadding = PaddingValues(top = 52.dp, bottom = 160.dp)) {
                    item {
                        DetailHeader(
                            title = ar.name,
                            subtitle = ar.subscribers.orEmpty(),
                            thumbnailUrl = ar.thumbnailUrl,
                            circular = true,
                            onPlayAll = { if (ar.topSongs.isNotEmpty()) onPlayTracks(ar.topSongs, 0, false) },
                            onShuffleAll = { if (ar.topSongs.isNotEmpty()) onPlayTracks(ar.topSongs, 0, true) }
                        )
                    }
                    if (ar.topSongs.isNotEmpty()) {
                        item {
                            Text(
                                text = "Canciones populares",
                                color = YtTextPrimary,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                        itemsIndexed(
                            items = ar.topSongs,
                            key = { idx, t -> "art_top_${idx}_${t.videoId}" },
                            contentType = { _, _ -> "track_row" }
                        ) { idx, track ->
                            TrackRow(
                                track = track,
                                isPlaying = track.videoId == currentVideoId,
                                onClick = { onPlayTracks(ar.topSongs, idx, false) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onToggleLike = { onToggleLike(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onDownload = { onDownloadTrack(track) },
                                onRemoveDownload = { onRemoveDownload(track.videoId) },
                                onOpenAlbum = onOpenAlbum
                            )
                        }
                    }
                    items(
                        items = ar.shelves,
                        key = { s -> "art_sh_${s.title}" },
                        contentType = { "artist_shelf" }
                    ) { shelf ->
                        Column(modifier = Modifier.padding(top = 18.dp)) {
                            if (shelf.title.isNotBlank()) {
                                Text(
                                    text = shelf.title,
                                    color = YtTextPrimary,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(
                                    items = shelf.items,
                                    key = { c -> "art_c_${c.videoId ?: c.browseId ?: c.title}" },
                                    contentType = { "carousel_card" }
                                ) { card ->
                                    CarouselCardItem(card = card, onClick = {
                                        when (card.kind) {
                                            ItemKind.SONG, ItemKind.VIDEO -> card.toTrack()?.let(onPlayTrack)
                                            ItemKind.ALBUM -> card.browseId?.let(onOpenAlbum)
                                            ItemKind.ARTIST -> card.browseId?.let(onOpenArtist)
                                            ItemKind.PLAYLIST -> card.browseId?.let(onOpenPlaylist)
                                        }
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }
        DetailFloatingBackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart))
    }
}

@Composable
fun PlaylistDetailScreen(
    engine: YtMusicEngine,
    browseId: String?,
    localPlaylistId: Long?,
    currentVideoId: String?,
    signedIn: Boolean = false,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onDownloadTracks: (List<Track>) -> Unit = {},
    onRemoveDownload: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit,
    onToast: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = LocalPlayerSettings.current
    var playlist by remember { mutableStateOf<PlaylistDetail?>(null) }
    var isDownloadsPlaylist by remember { mutableStateOf(false) }
    var showRegenDialog by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var detailPalette by remember { mutableStateOf<CoverColorPalette?>(null) }
    val downloadsMap by TrackDownloadManager.downloads.collectAsState()
    val dlStats by TrackDownloadManager.stats.collectAsState()
    val dlSyncMsg by TrackDownloadManager.autoSyncMessage.collectAsState()
    val downloadsVersion by TrackDownloadManager.downloadsVersion.collectAsState()

    fun load() {
        scope.launch {
            isLoading = playlist == null
            errorMsg = null
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    when {
                        localPlaylistId != null -> {
                            val dlId = runCatching { engine.getDownloadsPlaylistId() }.getOrNull()
                            isDownloadsPlaylist = dlId != null && dlId == localPlaylistId
                            engine.getLocalPlaylist(localPlaylistId)
                        }
                        browseId != null -> {
                            isDownloadsPlaylist = false
                            engine.getPlaylist(browseId)
                        }
                        else -> throw IllegalArgumentException("Missing playlist id")
                    }
                }
            }
            res.onSuccess { playlist = it; isLoading = false }
                .onFailure { errorMsg = it.message ?: "Error al cargar playlist"; isLoading = false }
        }
    }

    LaunchedEffect(browseId, localPlaylistId) { load() }
    LaunchedEffect(downloadsVersion) {
        if (isDownloadsPlaylist && downloadsVersion > 0L) {
            load()
        }
    }
    LaunchedEffect(playlist?.thumbnailUrl) {
        detailPalette = extractCoverPalette(context, playlist?.thumbnailUrl)
    }

    Box(modifier = Modifier.fillMaxSize().background(YtBlack)) {
        DetailTopAuraBackdrop(auraColor = detailPalette?.primaryAccent)
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(top = 56.dp)) { CenteredLoading() }
            errorMsg != null -> Box(Modifier.fillMaxSize().padding(top = 56.dp)) { ErrorStateBox(errorMsg!!, onRetry = { load() }) }
            playlist != null -> {
                val p = playlist!!
                val firstTrackVid = p.tracks.firstOrNull()?.videoId
                val headerCoverModel = if (isDownloadsPlaylist) {
                    offlineAwareCoverModel(firstTrackVid, p.thumbnailUrl)
                } else {
                    p.thumbnailUrl
                }
                LazyColumn(contentPadding = PaddingValues(top = 52.dp, bottom = 160.dp)) {
                    item {
                        val sizeMb = String.format(Locale.US, "%.1f", dlStats.totalSizeBytes / (1024f * 1024f))
                        val headerSub = if (isDownloadsPlaylist) {
                            dlSyncMsg ?: "${p.tracks.size} canciones (${dlStats.autoCount} auto · ${dlStats.manualCount} propias) • $sizeMb MB"
                        } else {
                            p.subtitle.ifBlank { p.author.orEmpty() }
                        }
                        DetailHeader(
                            title = p.title,
                            subtitle = headerSub,
                            thumbnailUrl = p.thumbnailUrl,
                            coverModelOverride = headerCoverModel,
                            circular = false,
                            onPlayAll = { if (p.tracks.isNotEmpty()) onPlayTracks(p.tracks, 0, false) },
                            onShuffleAll = { if (p.tracks.isNotEmpty()) onPlayTracks(p.tracks, 0, true) },
                            onDownloadAll = if (!isDownloadsPlaylist && settings.downloadsEnabled && p.tracks.isNotEmpty()) {
                                { onDownloadTracks(p.tracks) }
                            } else null,
                            onRegenerate = if (isDownloadsPlaylist) {
                                { showRegenDialog = true }
                            } else null
                        )
                    }
                    itemsIndexed(
                        items = p.tracks,
                        key = { idx, t -> "pl_${idx}_${t.videoId}" },
                        contentType = { _, _ -> "track_row" }
                    ) { idx, track ->
                        val dlItem = if (isDownloadsPlaylist) downloadsMap[track.videoId] else null
                        val originBadge = if (isDownloadsPlaylist && dlItem != null) {
                            if (dlItem.origin == DownloadOrigin.MANUAL) "Propia" else "Auto"
                        } else null
                        TrackRow(
                            track = track,
                            isPlaying = track.videoId == currentVideoId,
                            originBadge = originBadge,
                            onClick = { onPlayTracks(p.tracks, idx, false) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onToggleLike = { onToggleLike(track) },
                            onAddToPlaylist = if (!p.isLocal) ({ onAddToPlaylist(track) }) else null,
                            onDownload = { onDownloadTrack(track) },
                            onRemoveDownload = { onRemoveDownload(track.videoId) },
                            onOpenArtist = onOpenArtist,
                            onRemove = when {
                                isDownloadsPlaylist -> {
                                    {
                                        onRemoveDownload(track.videoId)
                                    }
                                }
                                p.isLocal && localPlaylistId != null -> {
                                    {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                engine.removeTrackFromPlaylist(localPlaylistId, track.videoId)
                                            }
                                            load()
                                        }
                                    }
                                }
                                !p.isLocal && signedIn &&
                                    p.browseId != "VLLM" &&
                                    !p.playlistId.isNullOrBlank() &&
                                    !p.playlistId!!.startsWith("RD") &&
                                    !p.playlistId!!.startsWith("OLAK") -> {
                                    {
                                        val remotePid = p.playlistId!!
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                runCatching { engine.removeTrackFromRemotePlaylist(remotePid, track.videoId) }
                                            }
                                            load()
                                        }
                                    }
                                }
                                else -> null
                            }
                        )
                    }
                }
            }
        }
        DetailFloatingBackButton(onBack = onBack, modifier = Modifier.align(Alignment.TopStart))

        if (showRegenDialog) {
            val onAccent = if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
                LocalCoverPalette.current?.onPrimary ?: Color(0xFF101218)
            } else {
                Color.White
            }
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
                            onToast("Lista renovada ($removed auto eliminadas; propias intactas)")
                            load()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed, contentColor = onAccent),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Conservar mis descargas propias", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = {
                        showRegenDialog = false
                        scope.launch {
                            val removed = TrackDownloadManager.regenerateAutoPlaylist(includeManual = true)
                            onToast("Toda la lista borrada ($removed canciones)")
                            load()
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Borrar todo (incluyendo propias)", color = Color(0xFFFF6E6E), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun DetailTopAuraBackdrop(auraColor: Color?) {
    val coverPalette = LocalCoverPalette.current
    val resolved = auraColor ?: coverPalette?.primaryAccent ?: YtRed
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(340.dp)
            .background(
                Brush.verticalGradient(
                    0.0f to resolved.copy(alpha = 0.28f),
                    0.45f to resolved.copy(alpha = 0.12f),
                    0.80f to resolved.copy(alpha = 0.03f),
                    1.0f to Color.Transparent
                )
            )
    )
}

@Composable
private fun DetailFloatingBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    val glass = settings.visualStyle == VisualStyle.LIQUID_GLASS
    val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null
    val btnMod = when {
        glass -> Modifier
            .padding(10.dp)
            .size(40.dp)
            .liquidGlass(
                enabled = true,
                shape = CircleShape,
                hazeState = null,
                transparency = settings.liquidGlassTransparency,
                elevated = true,
                borderWidth = 0.85.dp
            )
        isMatYou -> Modifier
            .padding(10.dp)
            .size(40.dp)
            .clip(CircleShape)
            .background(coverPalette!!.primaryContainer.copy(alpha = 0.72f))
        else -> Modifier
            .padding(10.dp)
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.34f))
    }
    Box(
        modifier = modifier.then(btnMod).clickable(onClick = onBack),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Atrás",
            tint = YtTextPrimary,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun DetailHeader(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    circular: Boolean,
    coverModelOverride: Any? = null,
    onSubtitleClick: (() -> Unit)? = null,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onDownloadAll: (() -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null
) {
    val settings = LocalPlayerSettings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val coverShape = when {
            circular -> CircleShape
            settings.visualStyle == VisualStyle.MATERIAL_YOU -> RoundedCornerShape(36.dp)
            else -> RoundedCornerShape(14.dp)
        }
        Box(
            modifier = Modifier
                .size(200.dp)
                .clip(coverShape)
                .background(YtSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            val coverModel = coverModelOverride ?: thumbnailUrl
            if (coverModel != null && coverModel.toString().isNotBlank()) {
                AsyncImage(
                    model = coverModel,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Filled.MusicNote, null, tint = YtTextSecondary, modifier = Modifier.size(64.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            color = YtTextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = if (onSubtitleClick != null) YtRed else YtTextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = if (onSubtitleClick != null) Modifier.clickable(onClick = onSubtitleClick) else Modifier
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AdaptiveActionButton(
                text = "Reproducir",
                icon = Icons.Filled.PlayArrow,
                primary = true,
                onClick = onPlayAll
            )
            AdaptiveActionButton(
                text = "Aleatorio",
                icon = Icons.Filled.Shuffle,
                primary = false,
                onClick = onShuffleAll
            )
        }
        if (onDownloadAll != null || onRegenerate != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                onDownloadAll?.let { action ->
                    AdaptiveActionButton(
                        text = "Descargar todo",
                        icon = Icons.Filled.Download,
                        primary = false,
                        onClick = action
                    )
                }
                onRegenerate?.let { action ->
                    AdaptiveActionButton(
                        text = "Renovar lista",
                        icon = Icons.Filled.Refresh,
                        primary = false,
                        onClick = action
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
