package com.ytmusic.rust.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import android.os.SystemClock
import dev.chrisbanes.haze.HazeState
import java.util.UUID
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ytmusic.rust.data.ReleaseNoteBlock
import com.ytmusic.rust.data.VisualStyle
import com.ytmusic.rust.playback.TrackDownloadManager
import com.ytmusic.rust.ui.theme.LocalCoverPalette
import com.ytmusic.rust.ui.theme.LocalPlayerSettings
import com.ytmusic.rust.ui.theme.YtBlack
import com.ytmusic.rust.ui.theme.YtDivider
import com.ytmusic.rust.ui.theme.YtRed
import com.ytmusic.rust.ui.theme.YtSurface
import com.ytmusic.rust.ui.theme.YtSurfaceVariant
import com.ytmusic.rust.ui.theme.YtTextPrimary
import com.ytmusic.rust.ui.theme.YtTextSecondary
import uniffi.ytmusic_core.ArtistRef
import uniffi.ytmusic_core.BrowseCard
import uniffi.ytmusic_core.DownloadOrigin
import uniffi.ytmusic_core.DownloadStatus
import uniffi.ytmusic_core.ItemKind
import uniffi.ytmusic_core.LocalPlaylist
import uniffi.ytmusic_core.Track

fun offlineAwareCoverModel(videoId: String?, remoteUrl: String?): Any? {
    if (!videoId.isNullOrBlank()) {
        val local = TrackDownloadManager.getCompletedCoverFile(videoId)
        if (local != null) return local
    }
    return remoteUrl
}

data class TrackActionSheetRequest(
    val track: Track,
    val onPlayNext: (() -> Unit)? = null,
    val onAddToQueue: (() -> Unit)? = null,
    val onToggleLike: (() -> Unit)? = null,
    val onAddToPlaylist: (() -> Unit)? = null,
    val onDownload: (() -> Unit)? = null,
    val onRemoveDownload: (() -> Unit)? = null,
    val onOpenArtist: ((String) -> Unit)? = null,
    val onOpenAlbum: ((String) -> Unit)? = null,
    val onRemove: (() -> Unit)? = null
)

val LocalMainHazeState = compositionLocalOf<HazeState?> { null }
val LocalActiveHazeSource = compositionLocalOf<HazeState?> { null }
val LocalTrackActionSheetLauncher = compositionLocalOf<((TrackActionSheetRequest) -> Unit)?> { null }

/**
 * Root-level modal portal state so dialogs declared inside `NavHost` screens
 * (`LibraryScreen`, `DetailScreens`, `SettingsScreen`) project cleanly OUTSIDE
 * `liquidGlassSource(mainHazeState)`, preventing Haze circular RenderNode crashes
 * while delivering live Liquid Glass blur over the entire app (including MiniPlayer & NavBar).
 */
class RootModalPortalState {
    private val _entries = mutableStateListOf<Pair<String, @Composable () -> Unit>>()
    val entries: List<Pair<String, @Composable () -> Unit>>
        get() = _entries

    fun register(id: String, content: @Composable () -> Unit) {
        val idx = _entries.indexOfFirst { it.first == id }
        if (idx >= 0) {
            _entries[idx] = id to content
        } else {
            _entries.add(id to content)
        }
    }

    fun unregister(id: String) {
        _entries.removeAll { it.first == id }
    }
}

val LocalRootModalPortal = compositionLocalOf<RootModalPortalState?> { null }

private val NON_ARTIST_SUBTITLE_LABELS = setOf(
    "canción", "cancion", "song",
    "vídeo", "video", "videoclip", "music video",
    "sencillo", "single", "ep",
    "álbum", "album",
    "artista", "artist", "perfil", "profile",
    "lista", "playlist", "episodio", "episode", "podcast"
)

private fun looksLikeMetaOrCount(seg: String): Boolean {
    val l = seg.trim().lowercase()
    if (l.isEmpty() || l in NON_ARTIST_SUBTITLE_LABELS) return true
    if (l.length == 4 && l.all { it.isDigit() }) return true
    if (l.contains(':') && l.all { it.isDigit() || it == ':' }) return true
    if (l.contains("reproduccion") || l.contains("vista") || l.contains("view") || l.contains("play") || l.contains("suscriptor") || l.contains("subscriber")) {
        return true
    }
    return false
}

@Composable
fun rememberDebouncedClick(delayMs: Long = 400L, onClick: () -> Unit): () -> Unit {
    val latestOnClick by rememberUpdatedState(onClick)
    var lastClickMs by remember { mutableLongStateOf(0L) }
    return remember(delayMs) {
        {
            val now = SystemClock.elapsedRealtime()
            if (now - lastClickMs >= delayMs) {
                lastClickMs = now
                latestOnClick()
            }
        }
    }
}

fun BrowseCard.toTrack(): Track? {
    val vid = videoId ?: return null
    val segments = subtitle.split("•").map { it.trim() }.filter { it.isNotEmpty() }
    val artistName = segments.firstOrNull { !looksLikeMetaOrCount(it) }
        ?: segments.firstOrNull().orEmpty()
    val resolvedDurationText = durationText ?: segments.firstOrNull { seg ->
        seg.contains(':') && seg.length <= 9 && seg.all { it.isDigit() || it == ':' }
    }
    return Track(
        videoId = vid,
        title = title,
        artists = if (artistName.isNotEmpty()) listOf(ArtistRef(artistName, artistBrowseId)) else emptyList(),
        artistDisplay = artistName,
        albumTitle = null,
        albumBrowseId = null,
        durationText = resolvedDurationText,
        durationMs = resolvedDurationText?.let { parseDurationMs(it) },
        thumbnailUrl = thumbnailUrl,
        isExplicit = false,
        isVideo = kind == ItemKind.VIDEO
    )
}

fun parseDurationMs(text: String): ULong? {
    val parts = text.trim().split(":")
    if (parts.size !in 2..3) return null
    var secs = 0UL
    for (p in parts) {
        val n = p.toULongOrNull() ?: return null
        secs = secs * 60UL + n
    }
    return secs * 1000UL
}

fun formatTimeMs(ms: Long): String {
    val totalSecs = (ms.coerceAtLeast(0L) / 1000L)
    val mins = totalSecs / 60L
    val secs = totalSecs % 60L
    return if (mins >= 60L) {
        val hrs = mins / 60L
        val remMins = mins % 60L
        "%d:%02d:%02d".format(hrs, remMins, secs)
    } else {
        "%d:%02d".format(mins, secs)
    }
}

@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onToggleLike: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onRemoveDownload: (() -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    indexNumber: Int? = null,
    isPlaying: Boolean = false,
    originBadge: String? = null
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val settings = LocalPlayerSettings.current
    val sheetLauncher = LocalTrackActionSheetLauncher.current
    val downloadsMap by TrackDownloadManager.downloads.collectAsState()
    val dlInfo = downloadsMap[track.videoId]
    val activeProgressMap by TrackDownloadManager.activeProgress.collectAsState()
    val dlProgress = activeProgressMap[track.videoId]

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (indexNumber != null) {
            Text(
                text = indexNumber.toString(),
                color = if (isPlaying) YtRed else YtTextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.width(28.dp)
            )
        } else {
            val isMatYou = LocalPlayerSettings.current.visualStyle == VisualStyle.MATERIAL_YOU
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(if (isMatYou) RoundedCornerShape(16.dp) else RoundedCornerShape(6.dp))
                    .background(YtSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val coverModel = offlineAwareCoverModel(track.videoId, track.thumbnailUrl)
                if (coverModel != null) {
                    val ctx = LocalContext.current
                    val thumbReq = remember(coverModel) {
                        ImageRequest.Builder(ctx)
                            .data(coverModel)
                            .size(180, 180)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = thumbReq,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = YtTextSecondary
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isPlaying) YtRed else YtTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val sub = buildString {
                if (track.artistDisplay.isNotBlank()) append(track.artistDisplay)
                if (!track.durationText.isNullOrBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(track.durationText)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (dlInfo?.status == DownloadStatus.COMPLETED) {
                    Icon(
                        imageVector = Icons.Filled.DownloadDone,
                        contentDescription = "Descargada",
                        tint = if (dlInfo.origin == DownloadOrigin.MANUAL) Color(0xFF69F0AE) else YtTextSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                } else if (dlInfo?.status == DownloadStatus.QUEUED || dlInfo?.status == DownloadStatus.DOWNLOADING) {
                    CircularProgressIndicator(
                        color = YtRed,
                        strokeWidth = 1.6.dp,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = sub,
                    color = YtTextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!originBadge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (originBadge == "Propia") Color(0xFF69F0AE).copy(alpha = 0.16f)
                                else Color.White.copy(alpha = 0.10f)
                            )
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = originBadge,
                            color = if (originBadge == "Propia") Color(0xFF69F0AE) else YtTextSecondary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                } else if (dlProgress != null) {
                    Text(
                        text = "${(dlProgress * 100).toInt()}%",
                        color = YtRed,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Box {
            IconButton(
                onClick = {
                    if (sheetLauncher != null) {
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
                                onOpenAlbum = onOpenAlbum,
                                onRemove = onRemove
                            )
                        )
                    } else {
                        menuExpanded = true
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Opciones",
                    tint = YtTextSecondary
                )
            }
            if (menuExpanded) DropdownMenu(
                expanded = true,
                onDismissRequest = { menuExpanded = false },
                shape = adaptiveMenuShape(),
                containerColor = adaptiveMenuContainerColor(),
                border = adaptiveMenuBorder()
            ) {
                onPlayNext?.let { action ->
                    DropdownMenuItem(
                        text = { Text("Reproducir siguiente", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.PlaylistPlay, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; action() }
                    )
                }
                onAddToQueue?.let { action ->
                    DropdownMenuItem(
                        text = { Text("Añadir a la cola", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.QueueMusic, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; action() }
                    )
                }
                onToggleLike?.let { action ->
                    DropdownMenuItem(
                        text = { Text("Me gusta / Quitar", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Outlined.FavoriteBorder, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; action() }
                    )
                }
                onAddToPlaylist?.let { action ->
                    DropdownMenuItem(
                        text = { Text("Añadir a playlist", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.PlaylistAdd, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; action() }
                    )
                }
                if (settings.downloadsEnabled) {
                    if (dlInfo == null) {
                        onDownload?.let { action ->
                            DropdownMenuItem(
                                text = { Text("Descargar", color = YtTextPrimary) },
                                leadingIcon = { Icon(Icons.Filled.Download, null, tint = YtTextPrimary) },
                                onClick = { menuExpanded = false; action() }
                            )
                        }
                    } else if (dlInfo.origin == DownloadOrigin.AUTO) {
                        onDownload?.let { action ->
                            DropdownMenuItem(
                                text = { Text("Guardar como descarga propia", color = Color(0xFF69F0AE)) },
                                leadingIcon = { Icon(Icons.Filled.DownloadDone, null, tint = Color(0xFF69F0AE)) },
                                onClick = { menuExpanded = false; action() }
                            )
                        }
                        onRemoveDownload?.let { action ->
                            DropdownMenuItem(
                                text = { Text("Eliminar descarga", color = YtRed) },
                                leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = YtRed) },
                                onClick = { menuExpanded = false; action() }
                            )
                        }
                    } else {
                        onRemoveDownload?.let { action ->
                            DropdownMenuItem(
                                text = { Text("Eliminar descarga", color = YtRed) },
                                leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = YtRed) },
                                onClick = { menuExpanded = false; action() }
                            )
                        }
                    }
                }
                val artistId = track.artists.firstOrNull()?.browseId
                if (artistId != null && onOpenArtist != null) {
                    DropdownMenuItem(
                        text = { Text("Ir al artista", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Person, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; onOpenArtist(artistId) }
                    )
                }
                val albumId = track.albumBrowseId
                if (albumId != null && onOpenAlbum != null) {
                    DropdownMenuItem(
                        text = { Text("Ir al álbum", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Album, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; onOpenAlbum(albumId) }
                    )
                }
                onRemove?.let { action ->
                    DropdownMenuItem(
                        text = { Text("Quitar", color = YtRed) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = YtRed) },
                        onClick = { menuExpanded = false; action() }
                    )
                }
            }
        }
    }
}

@Composable
fun CarouselCardItem(
    card: BrowseCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isArtist = card.kind == ItemKind.ARTIST
    val isMatYou = LocalPlayerSettings.current.visualStyle == VisualStyle.MATERIAL_YOU
    val shape = when {
        isArtist -> CircleShape
        isMatYou -> RoundedCornerShape(26.dp)
        else -> RoundedCornerShape(10.dp)
    }
    val imageHeight = 148.dp
    val imageWidth = if (card.kind == ItemKind.VIDEO) 210.dp else 148.dp

    val debouncedClick = rememberDebouncedClick(delayMs = 400L, onClick = onClick)

    Column(
        modifier = modifier
            .width(imageWidth)
            .clickable(onClick = debouncedClick)
    ) {
        Box(
            modifier = Modifier
                .width(imageWidth)
                .height(imageHeight)
                .clip(shape)
                .background(YtSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            val cardCoverModel = offlineAwareCoverModel(card.videoId, card.thumbnailUrl)
            if (cardCoverModel != null) {
                val ctx = LocalContext.current
                val cardReq = remember(cardCoverModel) {
                    ImageRequest.Builder(ctx)
                        .data(cardCoverModel)
                        .size(420, 420)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = cardReq,
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(imageWidth)
                        .height(imageHeight)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = YtTextSecondary,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = card.title,
            color = YtTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (card.subtitle.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = card.subtitle,
                color = YtTextSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CenteredLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = YtRed)
    }
}

@Composable
fun ErrorStateBox(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = message, color = YtTextSecondary, fontSize = 14.sp)
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = YtRed)
        ) {
            Text("Reintentar", color = Color.White)
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    track: Track,
    remotePlaylists: List<BrowseCard> = emptyList(),
    playlists: List<LocalPlaylist>,
    onDismiss: () -> Unit,
    onSelectRemotePlaylist: ((String) -> Unit)? = null,
    onSelectPlaylist: (Long) -> Unit,
    onCreateAndAdd: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(playlists.isEmpty() && remotePlaylists.isEmpty()) }
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    val onAccent = if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
        coverPalette?.onPrimary ?: Color(0xFF101218)
    } else {
        Color.White
    }

    AdaptiveInTreeDialog(
        onDismissRequest = onDismiss,
        title = "Añadir a playlist",
        subtitle = track.title,
        confirmButton = {
            if (showCreate) {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = { onCreateAndAdd(newName.trim()) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = YtRed,
                        contentColor = onAccent
                    ),
                    shape = CircleShape
                ) {
                    Text("Crear y añadir", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = YtTextSecondary)
            }
        }
    ) {
        if (remotePlaylists.isNotEmpty() || playlists.isNotEmpty()) {
            val totalItems = remotePlaylists.size + playlists.size
            LazyColumn(modifier = Modifier.heightIn(max = (totalItems.coerceAtMost(5) * 54).dp)) {
                if (remotePlaylists.isNotEmpty() && onSelectRemotePlaylist != null) {
                    item {
                        Text(
                            text = "YouTube Music",
                            color = YtTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(remotePlaylists) { rpl ->
                        val pid = rpl.browseId ?: return@items
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectRemotePlaylist(pid) }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.QueueMusic, null, tint = YtRed, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(rpl.title, color = YtTextPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(rpl.subtitle.ifBlank { "Cuenta Google" }, color = YtTextSecondary, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
                if (playlists.isNotEmpty()) {
                    item {
                        Text(
                            text = "Locales",
                            color = YtTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectPlaylist(pl.id) }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (pl.isDownloadsPlaylist) Icons.Filled.DownloadDone else Icons.Filled.Favorite,
                                null,
                                tint = if (pl.isDownloadsPlaylist) YtRed else YtTextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(pl.name, color = YtTextPrimary, fontSize = 15.sp)
                                Text("${pl.trackCount} canciones", color = YtTextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
        if (showCreate) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Nueva playlist") },
                singleLine = true,
                shape = RoundedCornerShape(if (settings.visualStyle == VisualStyle.MATERIAL_YOU) 20.dp else 14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = YtRed,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    focusedTextColor = YtTextPrimary,
                    unfocusedTextColor = YtTextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            TextButton(onClick = { showCreate = true }) {
                Icon(Icons.Filled.Add, null, tint = YtRed)
                Spacer(Modifier.width(6.dp))
                Text("Crear nueva playlist", color = YtRed)
            }
        }
    }
}

/**
 * YouTube Music "Quick Picks"-style horizontal carousel of 4-row vertical columns.
 * Scrolls sideways column-by-column with snap fling behavior.
 */
@Composable
fun HorizontalFourRowShelf(
    items: List<BrowseCard>,
    currentVideoId: String?,
    onPlayTrack: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    onOpenArtist: (String) -> Unit,
    onCardClick: (BrowseCard) -> Unit
) {
    if (items.isEmpty()) return
    val columns = remember(items) { items.chunked(4) }
    val rowState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = rowState)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val colWidth = minOf(maxWidth * 0.84f, 340.dp)
        LazyRow(
            state = rowState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(columns) { col ->
                Column(
                    modifier = Modifier.width(colWidth),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    col.forEach { card ->
                        CompactFourRowItem(
                            card = card,
                            isPlaying = card.videoId != null && card.videoId == currentVideoId,
                            onPlayTrack = onPlayTrack,
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onToggleLike = onToggleLike,
                            onAddToPlaylist = onAddToPlaylist,
                            onDownload = onDownload,
                            onRemoveDownload = onRemoveDownload,
                            onOpenArtist = onOpenArtist,
                            onCardClick = onCardClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactFourRowItem(
    card: BrowseCard,
    isPlaying: Boolean,
    onPlayTrack: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownload: ((Track) -> Unit)? = null,
    onRemoveDownload: ((String) -> Unit)? = null,
    onOpenArtist: (String) -> Unit,
    onCardClick: (BrowseCard) -> Unit
) {
    val isArtist = card.kind == ItemKind.ARTIST
    val tr = remember(card) { card.toTrack() }
    var menuExpanded by remember { mutableStateOf(false) }
    val settings = LocalPlayerSettings.current
    val sheetLauncher = LocalTrackActionSheetLauncher.current
    val downloadsMap by TrackDownloadManager.downloads.collectAsState()
    val dlInfo = tr?.let { downloadsMap[it.videoId] }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                if (tr != null && (card.kind == ItemKind.SONG || card.kind == ItemKind.VIDEO)) {
                    onPlayTrack(tr)
                } else {
                    onCardClick(card)
                }
            }
            .padding(vertical = 5.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isMatYou = LocalPlayerSettings.current.visualStyle == VisualStyle.MATERIAL_YOU
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(
                    when {
                        isArtist -> CircleShape
                        isMatYou -> RoundedCornerShape(14.dp)
                        else -> RoundedCornerShape(7.dp)
                    }
                )
                .background(YtSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            val compactCover = offlineAwareCoverModel(card.videoId, card.thumbnailUrl)
            if (compactCover != null) {
                val ctx = LocalContext.current
                val req = remember(compactCover) {
                    ImageRequest.Builder(ctx)
                        .data(compactCover)
                        .size(160, 160)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp)
                )
            } else {
                Icon(Icons.Filled.MusicNote, null, tint = YtTextSecondary, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = card.title,
                color = if (isPlaying) YtRed else YtTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (card.subtitle.isNotBlank()) {
                Text(
                    text = card.subtitle,
                    color = YtTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (tr != null && (card.kind == ItemKind.SONG || card.kind == ItemKind.VIDEO)) {
            Box {
                IconButton(
                    onClick = {
                        if (sheetLauncher != null) {
                            sheetLauncher(
                                TrackActionSheetRequest(
                                    track = tr,
                                    onPlayNext = { onPlayNext(tr) },
                                    onAddToQueue = { onAddToQueue(tr) },
                                    onToggleLike = { onToggleLike(tr) },
                                    onAddToPlaylist = { onAddToPlaylist(tr) },
                                    onDownload = onDownload?.let { action -> { action(tr) } },
                                    onRemoveDownload = onRemoveDownload?.let { action -> { action(tr.videoId) } },
                                    onOpenArtist = { id -> onOpenArtist(id) }
                                )
                            )
                        } else {
                            menuExpanded = true
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Opciones",
                        tint = YtTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = adaptiveMenuShape(),
                    containerColor = adaptiveMenuContainerColor(),
                    border = adaptiveMenuBorder()
                ) {
                    DropdownMenuItem(
                        text = { Text("Reproducir siguiente", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.PlaylistPlay, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; onPlayNext(tr) }
                    )
                    DropdownMenuItem(
                        text = { Text("Añadir a la cola", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.QueueMusic, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; onAddToQueue(tr) }
                    )
                    DropdownMenuItem(
                        text = { Text("Me gusta / Quitar", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Outlined.FavoriteBorder, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; onToggleLike(tr) }
                    )
                    DropdownMenuItem(
                        text = { Text("Añadir a playlist", color = YtTextPrimary) },
                        leadingIcon = { Icon(Icons.Filled.PlaylistAdd, null, tint = YtTextPrimary) },
                        onClick = { menuExpanded = false; onAddToPlaylist(tr) }
                    )
                    if (settings.downloadsEnabled) {
                        if (dlInfo == null) {
                            onDownload?.let { action ->
                                DropdownMenuItem(
                                    text = { Text("Descargar", color = YtTextPrimary) },
                                    leadingIcon = { Icon(Icons.Filled.Download, null, tint = YtTextPrimary) },
                                    onClick = { menuExpanded = false; action(tr) }
                                )
                            }
                        } else {
                            if (dlInfo.origin == DownloadOrigin.AUTO) {
                                onDownload?.let { action ->
                                    DropdownMenuItem(
                                        text = { Text("Guardar como descarga propia", color = Color(0xFF69F0AE)) },
                                        leadingIcon = { Icon(Icons.Filled.DownloadDone, null, tint = Color(0xFF69F0AE)) },
                                        onClick = { menuExpanded = false; action(tr) }
                                    )
                                }
                            }
                            onRemoveDownload?.let { action ->
                                DropdownMenuItem(
                                    text = { Text("Eliminar descarga", color = YtRed) },
                                    leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = YtRed) },
                                    onClick = { menuExpanded = false; action(tr.videoId) }
                                )
                            }
                        }
                    }
                    val artId = tr.artists.firstOrNull()?.browseId
                    if (!artId.isNullOrBlank()) {
                        DropdownMenuItem(
                            text = { Text("Ir al artista", color = YtTextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Person, null, tint = YtTextPrimary) },
                            onClick = { menuExpanded = false; onOpenArtist(artId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun adaptiveMenuContainerColor(): Color {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    return when {
        settings.visualStyle == VisualStyle.LIQUID_GLASS -> Color(0xCC181B26)
        settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null ->
            lerp(YtSurface, coverPalette.primaryContainer, 0.72f)
        else -> YtSurfaceVariant
    }
}

@Composable
fun adaptiveMenuBorder(): androidx.compose.foundation.BorderStroke {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    return when {
        settings.visualStyle == VisualStyle.LIQUID_GLASS ->
            androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
        settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null ->
            androidx.compose.foundation.BorderStroke(1.1.dp, coverPalette.primaryAccent.copy(alpha = 0.34f))
        else -> androidx.compose.foundation.BorderStroke(0.8.dp, YtDivider)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.AdaptivePullRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean
) {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    val containerCol = when {
        settings.visualStyle == VisualStyle.LIQUID_GLASS -> Color(0xCC1B1F2E)
        settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null ->
            coverPalette.primaryContainer
        else -> YtSurfaceVariant
    }
    val spinnerCol = when {
        settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null ->
            coverPalette.primaryAccent
        else -> YtRed
    }
    PullToRefreshDefaults.Indicator(
        state = state,
        isRefreshing = isRefreshing,
        containerColor = containerCol,
        color = spinnerCol,
        modifier = Modifier.align(Alignment.TopCenter)
    )
}

/**
 * In-tree modal overlay rendered inside the root window so Haze `Liquid Glass` blur
 * samples the live screen behind the dialog, and `Material You` renders full dynamic palettes.
 */
@Composable
fun AdaptiveInTreeDialog(
    onDismissRequest: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    hazeState: HazeState? = LocalMainHazeState.current,
    leadingHeader: (@Composable () -> Unit)? = null,
    confirmButton: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val activeHazeSource = LocalActiveHazeSource.current
    val portal = LocalRootModalPortal.current

    if (activeHazeSource != null && portal != null) {
        val modalId = remember { UUID.randomUUID().toString() }
        val latestContent by rememberUpdatedState<@Composable () -> Unit> {
            AdaptiveInTreeDialogContent(
                onDismissRequest = onDismissRequest,
                title = title,
                subtitle = subtitle,
                hazeState = hazeState,
                leadingHeader = leadingHeader,
                confirmButton = confirmButton,
                dismissButton = dismissButton,
                content = content
            )
        }
        DisposableEffect(portal, modalId) {
            portal.register(modalId) { latestContent() }
            onDispose { portal.unregister(modalId) }
        }
        return
    }

    AdaptiveInTreeDialogContent(
        onDismissRequest = onDismissRequest,
        title = title,
        subtitle = subtitle,
        hazeState = hazeState,
        leadingHeader = leadingHeader,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        content = content
    )
}

@Composable
private fun AdaptiveInTreeDialogContent(
    onDismissRequest: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    hazeState: HazeState? = LocalMainHazeState.current,
    leadingHeader: (@Composable () -> Unit)? = null,
    confirmButton: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    val glass = settings.visualStyle == VisualStyle.LIQUID_GLASS
    val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null
    val dialogShape = adaptiveDialogShape()
    val safeHaze = hazeState?.takeIf { it !== LocalActiveHazeSource.current }

    BackHandler(enabled = true) { onDismissRequest() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (glass) 0.44f else 0.56f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismissRequest
            ),
        contentAlignment = Alignment.Center
    ) {
        val cardMod = when {
            glass -> Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .liquidGlass(
                    enabled = true,
                    shape = dialogShape,
                    hazeState = safeHaze,
                    blurDp = settings.liquidGlassBlurDp,
                    transparency = settings.liquidGlassTransparency,
                    elevated = true,
                    borderWidth = 1.15.dp,
                    fallbackColor = Color(0xE6151822)
                )
            isMatYou -> Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(dialogShape)
                .background(lerp(YtSurface, coverPalette!!.primaryContainer, 0.72f))
                .border(1.2.dp, coverPalette.primaryAccent.copy(alpha = 0.34f), dialogShape)
            else -> Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(dialogShape)
                .background(YtSurface)
                .border(0.9.dp, YtDivider, dialogShape)
        }

        Column(
            modifier = cardMod
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (leadingHeader != null) {
                leadingHeader()
            } else if (!title.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        color = YtTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = YtTextSecondary,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            content()
            if (dismissButton != null || confirmButton != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dismissButton?.invoke()
                    confirmButton?.invoke()
                }
            }
        }
    }
}

/**
 * In-tree contextual action sheet for any track's 3-dot button across Home, Search,
 * Library, Playlists, Albums, and Artists — samples live `mainHazeState` for real Liquid Glass
 * blur and applies expressive `Material You` palettes.
 */
@Composable
fun BoxScope.AdaptiveTrackActionSheet(
    request: TrackActionSheetRequest?,
    hazeState: HazeState?,
    onDismiss: () -> Unit
) {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    val glass = settings.visualStyle == VisualStyle.LIQUID_GLASS
    val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null

    AnimatedVisibility(
        visible = request != null,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (glass) 0.36f else 0.50f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onDismiss
                )
        )
    }

    AnimatedVisibility(
        visible = request != null,
        enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it },
        exit = slideOutVertically(tween(190, easing = FastOutSlowInEasing)) { it },
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        val req = request ?: return@AnimatedVisibility
        BackHandler(enabled = true) { onDismiss() }
        val tr = req.track
        val downloadsMap by TrackDownloadManager.downloads.collectAsState()
        val dlInfo = downloadsMap[tr.videoId]
        val sheetShape = RoundedCornerShape(topStart = if (isMatYou) 32.dp else 28.dp, topEnd = if (isMatYou) 32.dp else 28.dp)
        val sheetMod = when {
            glass -> Modifier
                .fillMaxWidth()
                .liquidGlass(
                    enabled = true,
                    shape = sheetShape,
                    hazeState = hazeState,
                    blurDp = settings.liquidGlassBlurDp,
                    transparency = settings.liquidGlassTransparency,
                    elevated = true,
                    borderWidth = 1.15.dp,
                    fallbackColor = Color(0xE8161924)
                )
            isMatYou -> Modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .background(lerp(YtSurface, coverPalette!!.primaryContainer, 0.78f))
                .border(1.2.dp, coverPalette.primaryAccent.copy(alpha = 0.32f), sheetShape)
            else -> Modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .background(YtSurface)
                .border(0.9.dp, YtDivider, sheetShape)
        }

        Column(
            modifier = sheetMod
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                )
                .navigationBarsPadding()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.42f))
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val coverModel = offlineAwareCoverModel(tr.videoId, tr.thumbnailUrl)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(if (isMatYou) 14.dp else 10.dp))
                        .background(YtSurfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (coverModel != null) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = tr.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Filled.MusicNote, null, tint = YtTextSecondary)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr.title,
                        color = YtTextPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tr.artistDisplay.ifBlank { "YouTube Music" },
                            color = YtTextSecondary,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (dlInfo?.status == DownloadStatus.COMPLETED) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(YtRed.copy(alpha = 0.20f))
                                    .padding(horizontal = 7.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (dlInfo.origin == DownloadOrigin.MANUAL) "Propia" else "Offline",
                                    color = if (isMatYou) coverPalette!!.primaryAccent else YtRed,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(6.dp))

            @Composable
            fun sheetRow(
                icon: ImageVector,
                label: String,
                tint: Color = YtTextPrimary,
                accentBadge: Boolean = false,
                onClick: () -> Unit
            ) {
                val badgeBg = when {
                    accentBadge && isMatYou -> coverPalette!!.primaryAccent.copy(alpha = 0.22f)
                    isMatYou -> coverPalette!!.primaryAccent.copy(alpha = 0.14f)
                    glass -> Color.White.copy(alpha = 0.12f)
                    else -> YtSurfaceVariant
                }
                val iconColor = when {
                    accentBadge -> tint
                    isMatYou -> coverPalette!!.primaryAccent
                    else -> tint
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(if (isMatYou) 20.dp else 14.dp))
                        .clickable {
                            onDismiss()
                            onClick()
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(if (isMatYou) CircleShape else RoundedCornerShape(10.dp))
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = label,
                        color = tint,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                req.onPlayNext?.let { action ->
                    sheetRow(Icons.Filled.PlaylistPlay, "Reproducir siguiente", onClick = action)
                }
                req.onAddToQueue?.let { action ->
                    sheetRow(Icons.Filled.QueueMusic, "Añadir a la cola", onClick = action)
                }
                req.onToggleLike?.let { action ->
                    sheetRow(Icons.Outlined.FavoriteBorder, "Me gusta / Quitar", onClick = action)
                }
                req.onAddToPlaylist?.let { action ->
                    sheetRow(Icons.Filled.PlaylistAdd, "Añadir a playlist", onClick = action)
                }
                if (settings.downloadsEnabled) {
                    if (dlInfo == null) {
                        req.onDownload?.let { action ->
                            sheetRow(Icons.Filled.Download, "Descargar (offline completo)", onClick = action)
                        }
                    } else if (dlInfo.origin == DownloadOrigin.AUTO) {
                        req.onDownload?.let { action ->
                            sheetRow(
                                Icons.Filled.DownloadDone,
                                "Guardar como descarga propia",
                                tint = if (isMatYou) coverPalette!!.primaryAccent else Color(0xFF69F0AE),
                                accentBadge = true,
                                onClick = action
                            )
                        }
                        req.onRemoveDownload?.let { action ->
                            sheetRow(
                                Icons.Filled.DeleteOutline,
                                "Eliminar descarga",
                                tint = Color(0xFFFF6E6E),
                                accentBadge = true,
                                onClick = action
                            )
                        }
                    } else {
                        req.onRemoveDownload?.let { action ->
                            sheetRow(
                                Icons.Filled.DeleteOutline,
                                "Eliminar descarga",
                                tint = Color(0xFFFF6E6E),
                                accentBadge = true,
                                onClick = action
                            )
                        }
                    }
                }
                val artistId = tr.artists.firstOrNull()?.browseId
                if (artistId != null && req.onOpenArtist != null) {
                    sheetRow(Icons.Rounded.Person, "Ir al artista", onClick = { req.onOpenArtist.invoke(artistId) })
                }
                val albumId = tr.albumBrowseId
                if (albumId != null && req.onOpenAlbum != null) {
                    sheetRow(Icons.Rounded.Album, "Ir al álbum", onClick = { req.onOpenAlbum.invoke(albumId) })
                }
                req.onRemove?.let { action ->
                    sheetRow(
                        Icons.Rounded.Delete,
                        "Quitar",
                        tint = Color(0xFFFF6E6E),
                        accentBadge = true,
                        onClick = action
                    )
                }
            }
        }
    }
}

@Composable
fun adaptiveDialogContainerColor(): Color {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    return when {
        settings.visualStyle == VisualStyle.LIQUID_GLASS -> Color(0xEE161822)
        settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null ->
            lerp(YtSurface, coverPalette.primaryContainer, 0.26f)
        else -> YtSurface
    }
}

@Composable
fun adaptiveDialogShape(): Shape =
    if (LocalPlayerSettings.current.visualStyle == VisualStyle.MATERIAL_YOU) {
        RoundedCornerShape(32.dp)
    } else {
        RoundedCornerShape(24.dp)
    }

@Composable
fun adaptiveMenuShape(): Shape =
    if (LocalPlayerSettings.current.visualStyle == VisualStyle.MATERIAL_YOU) {
        RoundedCornerShape(24.dp)
    } else {
        RoundedCornerShape(16.dp)
    }

@Composable
fun adaptiveDialogModifier(shape: Shape? = null): Modifier {
    val resolvedShape = shape ?: adaptiveDialogShape()
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    return when {
        settings.visualStyle == VisualStyle.LIQUID_GLASS -> Modifier
            .background(Color(0xDD14161F), resolvedShape)
            .liquidGlass(
                enabled = true,
                shape = resolvedShape,
                hazeState = null,
                transparency = (settings.liquidGlassTransparency * 0.75f).coerceIn(0.15f, 0.55f),
                elevated = true,
                borderWidth = 1.0.dp,
                fallbackColor = YtSurface
            )
        settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null -> Modifier
            .clip(resolvedShape)
            .background(lerp(YtSurface, coverPalette.primaryContainer, 0.28f))
            .border(1.dp, coverPalette.primaryAccent.copy(alpha = 0.22f), resolvedShape)
        else -> Modifier
            .clip(resolvedShape)
            .background(YtSurface)
            .border(0.8.dp, YtDivider, resolvedShape)
    }
}

@Composable
fun AdaptiveFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    when (settings.visualStyle) {
        VisualStyle.LIQUID_GLASS -> {
            val chipShape = RoundedCornerShape(18.dp)
            Row(
                modifier = modifier
                    .height(34.dp)
                    .liquidGlass(
                        enabled = true,
                        shape = chipShape,
                        hazeState = null,
                        transparency = settings.liquidGlassTransparency,
                        elevated = selected,
                        borderWidth = if (selected) 1.05.dp else 0.7.dp
                    )
                    .then(
                        if (selected) Modifier.background(Color.White.copy(alpha = 0.14f), chipShape)
                        else Modifier
                    )
                    .clickable(onClick = onClick)
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (selected) Color.White else Color.White.copy(alpha = 0.70f),
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = label,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.80f),
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        VisualStyle.MATERIAL_YOU -> {
            FilterChip(
                selected = selected,
                onClick = onClick,
                modifier = modifier,
                shape = CircleShape,
                leadingIcon = leadingIcon?.let { icon ->
                    {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) (coverPalette?.onPrimary ?: Color(0xFF101218)) else YtTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                },
                label = {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = coverPalette?.primaryAccent ?: YtRed,
                    selectedLabelColor = coverPalette?.onPrimary ?: Color(0xFF101218),
                    containerColor = coverPalette?.primaryContainer?.copy(alpha = 0.45f) ?: YtSurfaceVariant,
                    labelColor = YtTextPrimary
                ),
                border = null
            )
        }
        VisualStyle.ORIGINAL -> {
            FilterChip(
                selected = selected,
                onClick = onClick,
                modifier = modifier,
                leadingIcon = leadingIcon?.let { icon ->
                    {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) YtBlack else YtTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                },
                label = {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color.White,
                    selectedLabelColor = YtBlack,
                    containerColor = YtSurfaceVariant,
                    labelColor = YtTextPrimary
                ),
                border = null
            )
        }
    }
}

@Composable
fun AdaptiveActionButton(
    text: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = LocalPlayerSettings.current
    val coverPalette = LocalCoverPalette.current
    when (settings.visualStyle) {
        VisualStyle.LIQUID_GLASS -> {
            Row(
                modifier = modifier
                    .height(40.dp)
                    .liquidGlass(
                        enabled = true,
                        shape = CircleShape,
                        hazeState = null,
                        transparency = settings.liquidGlassTransparency,
                        elevated = primary,
                        borderWidth = if (primary) 1.1.dp else 0.8.dp
                    )
                    .then(
                        if (primary) Modifier.background(Color.White.copy(alpha = 0.12f), CircleShape)
                        else Modifier
                    )
                    .clickable(onClick = onClick)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        VisualStyle.MATERIAL_YOU -> {
            val container = if (primary) {
                coverPalette?.primaryAccent ?: YtRed
            } else {
                coverPalette?.primaryContainer?.copy(alpha = 0.72f) ?: YtSurfaceVariant
            }
            val content = if (primary) {
                coverPalette?.onPrimary ?: Color(0xFF101218)
            } else {
                YtTextPrimary
            }
            Button(
                onClick = onClick,
                modifier = modifier.height(46.dp),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
                shape = CircleShape
            ) {
                Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(text, color = content, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        VisualStyle.ORIGINAL -> {
            if (primary) {
                Button(
                    onClick = onClick,
                    modifier = modifier,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = YtBlack),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Icon(icon, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(text, fontWeight = FontWeight.SemiBold)
                }
            } else {
                androidx.compose.material3.OutlinedButton(
                    onClick = onClick,
                    modifier = modifier,
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = YtTextPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text(text, color = YtTextPrimary)
                }
            }
        }
    }
}

private val InlineMarkdownRegex = Regex("""\*\*(.+?)\*\*|`([^`]+)`|\*([^*\s][^*]*?)\*""")

private fun parseInlineMarkdown(
    text: String,
    primaryTextColor: Color,
    codeBg: Color
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in InlineMarkdownRegex.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val boldGroup = match.groups[1]?.value
        val codeGroup = match.groups[2]?.value
        val italicGroup = match.groups[3]?.value
        when {
            boldGroup != null -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = primaryTextColor))
                append(boldGroup)
                pop()
            }
            codeGroup != null -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        color = primaryTextColor,
                        background = codeBg,
                        fontSize = 11.5.sp
                    )
                )
                append(" $codeGroup ")
                pop()
            }
            italicGroup != null -> {
                pushStyle(
                    SpanStyle(
                        fontStyle = FontStyle.Italic,
                        color = primaryTextColor.copy(alpha = 0.9f)
                    )
                )
                append(italicGroup)
                pop()
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

@Composable
fun FormattedReleaseNotes(
    blocks: List<ReleaseNoteBlock>,
    maxBullets: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier
) {
    if (blocks.isEmpty()) return

    val totalBullets = remember(blocks) { blocks.count { it is ReleaseNoteBlock.BulletItem } }
    val codeBg = Color.White.copy(alpha = 0.12f)
    val primaryColor = YtTextPrimary
    val secondaryColor = YtTextSecondary

    val visibleBlocks = remember(blocks, maxBullets) {
        val result = mutableListOf<ReleaseNoteBlock>()
        var bulletCount = 0
        for (block in blocks) {
            when (block) {
                is ReleaseNoteBlock.BulletItem -> {
                    if (bulletCount >= maxBullets) break
                    result.add(block)
                    bulletCount++
                }
                is ReleaseNoteBlock.SectionHeading -> {
                    if (bulletCount >= maxBullets) break
                    result.add(block)
                }
                is ReleaseNoteBlock.Paragraph -> {
                    if (bulletCount >= maxBullets && result.any { it is ReleaseNoteBlock.BulletItem }) break
                    result.add(block)
                }
            }
        }
        while (result.lastOrNull() is ReleaseNoteBlock.SectionHeading) {
            result.removeAt(result.lastIndex)
        }
        result
    }
    val shownBullets = remember(visibleBlocks) { visibleBlocks.count { it is ReleaseNoteBlock.BulletItem } }
    val hiddenBullets = (totalBullets - shownBullets).coerceAtLeast(0)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        visibleBlocks.forEachIndexed { idx, block ->
            when (block) {
                is ReleaseNoteBlock.SectionHeading -> {
                    val lower = block.title.lowercase()
                    val accent = when {
                        lower.contains("añadido") || lower.contains("added") || lower.contains("nuevo") -> Color(0xFF69F0AE)
                        lower.contains("corregido") || lower.contains("fixed") || lower.contains("fix") -> Color(0xFF81D4FA)
                        lower.contains("cambiado") || lower.contains("changed") || lower.contains("mejorado") -> Color(0xFFFFD54F)
                        else -> YtRed
                    }
                    Box(
                        modifier = Modifier
                            .padding(top = if (idx > 0) 4.dp else 0.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = block.title,
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                is ReleaseNoteBlock.BulletItem -> {
                    val styled = remember(block.text, primaryColor, codeBg) {
                        parseInlineMarkdown(block.text, primaryColor, codeBg)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            color = YtRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(14.dp)
                        )
                        Text(
                            text = styled,
                            color = secondaryColor,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is ReleaseNoteBlock.Paragraph -> {
                    val styled = remember(block.text, primaryColor, codeBg) {
                        parseInlineMarkdown(block.text, primaryColor, codeBg)
                    }
                    Text(
                        text = styled,
                        color = secondaryColor,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }
        if (hiddenBullets > 0) {
            Text(
                text = if (hiddenBullets == 1) "+1 cambio más…" else "+$hiddenBullets cambios más…",
                color = secondaryColor.copy(alpha = 0.75f),
                fontSize = 11.5.sp,
                fontStyle = FontStyle.Italic,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
