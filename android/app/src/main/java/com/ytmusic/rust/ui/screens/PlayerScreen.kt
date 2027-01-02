package com.ytmusic.rust.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.ytmusic.rust.data.ALL_LYRICS_PROVIDERS
import com.ytmusic.rust.data.CoverStyle
import com.ytmusic.rust.data.LocalPerformanceProfile
import com.ytmusic.rust.data.MiniPlayerButton
import com.ytmusic.rust.data.PlayerSettings
import com.ytmusic.rust.data.QueueSwipeAction
import com.ytmusic.rust.data.VisualStyle
import com.ytmusic.rust.playback.AudioOutputDevice
import com.ytmusic.rust.playback.AudioOutputKind
import com.ytmusic.rust.playback.AudioOutputManager
import com.ytmusic.rust.playback.PlaybackUiState
import com.ytmusic.rust.playback.TrackDownloadManager
import com.ytmusic.rust.ui.components.AdaptiveInTreeDialog
import com.ytmusic.rust.ui.components.AnimatedAlbumCoverLayer
import com.ytmusic.rust.ui.components.AppleFullBleedCover
import com.ytmusic.rust.ui.components.BlurredAlbumBackdrop
import com.ytmusic.rust.ui.components.CenteredLoading
import com.ytmusic.rust.ui.components.LiquidGlassSlider
import com.ytmusic.rust.ui.components.LocalActiveHazeSource
import com.ytmusic.rust.ui.components.adaptiveDialogContainerColor
import com.ytmusic.rust.ui.components.adaptiveDialogModifier
import com.ytmusic.rust.ui.components.adaptiveDialogShape
import com.ytmusic.rust.ui.components.adaptiveMenuContainerColor
import com.ytmusic.rust.ui.components.adaptiveMenuShape
import com.ytmusic.rust.ui.components.formatTimeMs
import com.ytmusic.rust.ui.components.liquidGlass
import com.ytmusic.rust.ui.components.liquidGlassSource
import com.ytmusic.rust.ui.components.offlineAwareCoverModel
import com.ytmusic.rust.ui.theme.LocalCoverPalette
import com.ytmusic.rust.ui.theme.YtBlack
import com.ytmusic.rust.ui.theme.YtDivider
import com.ytmusic.rust.ui.theme.YtRed
import com.ytmusic.rust.ui.theme.YtSurface
import com.ytmusic.rust.ui.theme.YtSurfaceVariant
import com.ytmusic.rust.ui.theme.YtTextPrimary
import com.ytmusic.rust.ui.theme.YtTextSecondary
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.ytmusic_core.AnimatedArtwork
import uniffi.ytmusic_core.DownloadOrigin
import uniffi.ytmusic_core.DownloadStatus
import uniffi.ytmusic_core.DownloadedTrack
import uniffi.ytmusic_core.LyricLine
import uniffi.ytmusic_core.LyricsProviderCandidate
import uniffi.ytmusic_core.LyricsResult
import uniffi.ytmusic_core.RepeatMode
import uniffi.ytmusic_core.Track
import uniffi.ytmusic_core.YtMusicEngine
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PlayerInitialSheet {
    NONE,
    LYRICS,
    QUEUE
}

@Composable
private fun MiniPlayerProgressBar(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    alpha: Float = 0.94f,
    barColor: Color = Color.White,
    heightDp: androidx.compose.ui.unit.Dp = 2.dp
) {
    val positionMs by positionFlow.collectAsState()
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    LinearProgressIndicator(
        progress = { progress },
        color = barColor.copy(alpha = alpha),
        trackColor = Color.White.copy(alpha = 0.16f),
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp)
    )
}

@Composable
fun MiniPlayer(
    state: PlaybackUiState,
    positionFlow: StateFlow<Long>,
    settings: PlayerSettings,
    hazeState: HazeState? = null,
    animatedMediaSource: String? = null,
    animatedCoverActive: Boolean = false,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit
) {
    val track = state.currentTrack ?: return
    val coverModel = offlineAwareCoverModel(track.videoId, track.thumbnailUrl)
    val glass = settings.liquidGlassEnabled
    val isMaterialYou = settings.visualStyle == VisualStyle.MATERIAL_YOU
    val coverPalette = LocalCoverPalette.current
    val blurDp = settings.liquidGlassBlurDp
    val transparency = settings.liquidGlassTransparency
    val capsuleShape = RoundedCornerShape(22.dp)
    val buttons = settings.miniPlayerButtons.take(3)

    if (isMaterialYou && coverPalette != null) {
        val m3CapsuleShape = RoundedCornerShape(30.dp)
        val m3MiniPlayCorner by animateDpAsState(
            targetValue = if (state.isPlaying) 12.dp else 20.dp,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "m3MiniPlayCorner"
        )
        val m3MiniPlayWidth by animateDpAsState(
            targetValue = if (state.isPlaying) 38.dp else 44.dp,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "m3MiniPlayWidth"
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .clip(m3CapsuleShape)
                .background(coverPalette.primaryContainer)
                .border(1.dp, coverPalette.primaryAccent.copy(alpha = 0.24f), m3CapsuleShape)
                .clickable(onClick = onClick)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(YtSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (coverModel != null && coverModel.toString().isNotBlank()) {
                            AsyncImage(
                                model = coverModel,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Filled.MusicNote, null, tint = YtTextSecondary)
                        }
                        if (animatedCoverActive && !animatedMediaSource.isNullOrBlank()) {
                            AnimatedAlbumCoverLayer(
                                mediaSource = animatedMediaSource,
                                isActive = true,
                                fadeBottomAppleStyle = false,
                                maxVideoSizePx = 486,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    AnimatedContent(
                        targetState = track.videoId to Pair(track.title, track.artistDisplay),
                        contentKey = { it.first },
                        transitionSpec = {
                            (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 12 }) togetherWith
                                fadeOut(tween(140))
                        },
                        label = "miniTitleM3",
                        modifier = Modifier.weight(1f)
                    ) { (_, info) ->
                        Column {
                            Text(info.first, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(info.second, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        buttons.forEach { btn ->
                            val isPrimary = btn == MiniPlayerButton.PLAY_PAUSE
                            val onBtnClick = when (btn) {
                                MiniPlayerButton.PREVIOUS -> onSkipPrevious
                                MiniPlayerButton.LIKE -> onToggleLike
                                MiniPlayerButton.PLAY_PAUSE -> onTogglePlayPause
                                MiniPlayerButton.NEXT -> onSkipNext
                                MiniPlayerButton.LYRICS -> onOpenLyrics
                                MiniPlayerButton.QUEUE -> onOpenQueue
                            }
                            val btnMod = if (isPrimary) {
                                Modifier
                                    .width(m3MiniPlayWidth)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(m3MiniPlayCorner))
                                    .background(coverPalette.primaryAccent)
                            } else {
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                            }
                            Box(
                                modifier = btnMod.clickable(onClick = onBtnClick),
                                contentAlignment = Alignment.Center
                            ) {
                                val iconTint = if (isPrimary) coverPalette.onPrimary else Color.White
                                when (btn) {
                                    MiniPlayerButton.PREVIOUS -> Icon(Icons.Filled.SkipPrevious, "Anterior", tint = iconTint, modifier = Modifier.size(19.dp))
                                    MiniPlayerButton.LIKE -> Icon(
                                        imageVector = if (state.isCurrentLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = "Me gusta",
                                        tint = if (state.isCurrentLiked) YtRed else iconTint,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    MiniPlayerButton.PLAY_PAUSE -> if (state.isBuffering) {
                                        CircularProgressIndicator(color = iconTint, strokeWidth = 2.dp, modifier = Modifier.size(17.dp))
                                    } else {
                                        Icon(if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Reproducir / Pausar", tint = iconTint, modifier = Modifier.size(20.dp))
                                    }
                                    MiniPlayerButton.NEXT -> Icon(Icons.Filled.SkipNext, "Siguiente", tint = iconTint, modifier = Modifier.size(19.dp))
                                    MiniPlayerButton.LYRICS -> Icon(Icons.Filled.Lyrics, "Letra", tint = iconTint, modifier = Modifier.size(17.dp))
                                    MiniPlayerButton.QUEUE -> Icon(Icons.AutoMirrored.Filled.QueueMusic, "Cola", tint = iconTint, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                MiniPlayerProgressBar(
                    positionFlow = positionFlow,
                    durationMs = state.durationMs,
                    alpha = 0.96f,
                    barColor = coverPalette.primaryAccent,
                    heightDp = 3.dp
                )
            }
        }
    } else if (glass) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .liquidGlass(
                    enabled = true,
                    shape = capsuleShape,
                    hazeState = hazeState,
                    blurDp = blurDp,
                    transparency = transparency,
                    elevated = true
                )
                .clickable(onClick = onClick)
        ) {
            // Only draw blurred cover tint when Haze isn't already sampling live backdrop
            if (hazeState == null) {
                BlurredAlbumBackdrop(
                    artworkUrl = track.thumbnailUrl,
                    backdropBlurPercent = settings.backdropBlurPercent.coerceAtLeast(65f),
                    transparency = transparency,
                    liquidGlassEnabled = true,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.18f)
                )
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                            .background(YtSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (coverModel != null && coverModel.toString().isNotBlank()) {
                            AsyncImage(
                                model = coverModel,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Filled.MusicNote, null, tint = YtTextSecondary)
                        }
                        if (animatedCoverActive && !animatedMediaSource.isNullOrBlank()) {
                            AnimatedAlbumCoverLayer(
                                mediaSource = animatedMediaSource,
                                isActive = true,
                                fadeBottomAppleStyle = false,
                                maxVideoSizePx = 486,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    AnimatedContent(
                        targetState = track.videoId to Pair(track.title, track.artistDisplay),
                        contentKey = { it.first },
                        transitionSpec = {
                            (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 12 }) togetherWith
                                fadeOut(tween(140))
                        },
                        label = "miniTitleGlass",
                        modifier = Modifier.weight(1f)
                    ) { (_, info) ->
                        Column {
                            Text(
                                text = info.first,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = info.second,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        buttons.forEach { btn ->
                            val isPrimary = btn == MiniPlayerButton.PLAY_PAUSE
                            val onBtnClick = when (btn) {
                                MiniPlayerButton.PREVIOUS -> onSkipPrevious
                                MiniPlayerButton.LIKE -> onToggleLike
                                MiniPlayerButton.PLAY_PAUSE -> onTogglePlayPause
                                MiniPlayerButton.NEXT -> onSkipNext
                                MiniPlayerButton.LYRICS -> onOpenLyrics
                                MiniPlayerButton.QUEUE -> onOpenQueue
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .liquidGlass(
                                        enabled = true,
                                        shape = CircleShape,
                                        hazeState = null,
                                        transparency = transparency,
                                        elevated = isPrimary,
                                        borderWidth = 0.85.dp
                                    )
                                    .clickable(onClick = onBtnClick),
                                contentAlignment = Alignment.Center
                            ) {
                                when (btn) {
                                    MiniPlayerButton.PREVIOUS -> Icon(Icons.Filled.SkipPrevious, "Anterior", tint = Color.White, modifier = Modifier.size(19.dp))
                                    MiniPlayerButton.LIKE -> Icon(
                                        imageVector = if (state.isCurrentLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = "Me gusta",
                                        tint = if (state.isCurrentLiked) YtRed else Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    MiniPlayerButton.PLAY_PAUSE -> if (state.isBuffering) {
                                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(17.dp))
                                    } else {
                                        Icon(
                                            imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = "Reproducir / Pausar",
                                            tint = Color.White,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    MiniPlayerButton.NEXT -> Icon(Icons.Filled.SkipNext, "Siguiente", tint = Color.White, modifier = Modifier.size(19.dp))
                                    MiniPlayerButton.LYRICS -> Icon(Icons.Filled.Lyrics, "Letra", tint = Color.White, modifier = Modifier.size(17.dp))
                                    MiniPlayerButton.QUEUE -> Icon(Icons.AutoMirrored.Filled.QueueMusic, "Cola", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                MiniPlayerProgressBar(
                    positionFlow = positionFlow,
                    durationMs = state.durationMs,
                    alpha = 0.94f
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(YtSurface)
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(YtSurfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (coverModel != null && coverModel.toString().isNotBlank()) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Filled.MusicNote, null, tint = YtTextSecondary)
                    }
                    if (animatedCoverActive && !animatedMediaSource.isNullOrBlank()) {
                        AnimatedAlbumCoverLayer(
                            mediaSource = animatedMediaSource,
                            isActive = true,
                            fadeBottomAppleStyle = false,
                            maxVideoSizePx = 486,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                AnimatedContent(
                    targetState = track.videoId to Pair(track.title, track.artistDisplay),
                    contentKey = { it.first },
                    transitionSpec = {
                        (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 12 }) togetherWith
                            fadeOut(tween(140))
                    },
                    label = "miniTitleOrig",
                    modifier = Modifier.weight(1f)
                ) { (_, info) ->
                    Column {
                        Text(
                            text = info.first,
                            color = YtTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = info.second,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    buttons.forEach { btn ->
                        val onBtnClick = when (btn) {
                            MiniPlayerButton.PREVIOUS -> onSkipPrevious
                            MiniPlayerButton.LIKE -> onToggleLike
                            MiniPlayerButton.PLAY_PAUSE -> onTogglePlayPause
                            MiniPlayerButton.NEXT -> onSkipNext
                            MiniPlayerButton.LYRICS -> onOpenLyrics
                            MiniPlayerButton.QUEUE -> onOpenQueue
                        }
                        IconButton(onClick = onBtnClick, modifier = Modifier.size(36.dp)) {
                            when (btn) {
                                MiniPlayerButton.PREVIOUS -> Icon(Icons.Filled.SkipPrevious, "Anterior", tint = Color.White)
                                MiniPlayerButton.LIKE -> Icon(
                                    imageVector = if (state.isCurrentLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Me gusta",
                                    tint = if (state.isCurrentLiked) YtRed else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                MiniPlayerButton.PLAY_PAUSE -> if (state.isBuffering) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                } else {
                                    Icon(
                                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = "Reproducir / Pausar",
                                        tint = Color.White
                                    )
                                }
                                MiniPlayerButton.NEXT -> Icon(Icons.Filled.SkipNext, "Siguiente", tint = Color.White)
                                MiniPlayerButton.LYRICS -> Icon(Icons.Filled.Lyrics, "Letra", tint = Color.White, modifier = Modifier.size(20.dp))
                                MiniPlayerButton.QUEUE -> Icon(Icons.AutoMirrored.Filled.QueueMusic, "Cola", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
            MiniPlayerProgressBar(
                positionFlow = positionFlow,
                durationMs = state.durationMs,
                alpha = 0.92f
            )
        }
    }
}

@Composable
fun FullPlayerScreen(
    engine: YtMusicEngine,
    state: PlaybackUiState,
    positionFlow: StateFlow<Long>,
    settings: PlayerSettings,
    animatedArtwork: AnimatedArtwork? = null,
    localAnimatedCoverPath: String? = null,
    isVisible: Boolean = true,
    initialSheet: PlayerInitialSheet = PlayerInitialSheet.NONE,
    onConsumeInitialSheet: () -> Unit = {},
    getCurrentPositionMs: () -> Long,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onRemoveDownload: (String) -> Unit = {},
    onSkipToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onMoveQueueItemToPlayNext: (Int) -> Boolean,
    onToggleLikeTrack: (Track) -> Unit,
    onSelectAudioOutput: (Int?) -> Unit = {},
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val track = state.currentTrack ?: return
    val context = LocalContext.current
    val perf = LocalPerformanceProfile.current
    val playerHazeState = remember { HazeState() }
    val downloadsMap by TrackDownloadManager.downloads.collectAsState()
    val currentDownload = downloadsMap[track.videoId]
    val audioOutputDevices by remember(context) { AudioOutputManager.observeDevices(context) }
        .collectAsState(initial = emptyList())
    val selectedOutputDeviceId by AudioOutputManager.selectedDeviceId.collectAsState()
    val activeOutputDevice = remember(audioOutputDevices, selectedOutputDeviceId) {
        AudioOutputManager.resolveActiveDevice(audioOutputDevices, selectedOutputDeviceId)
    }
    val outputIcon = when (activeOutputDevice?.kind) {
        AudioOutputKind.BLUETOOTH_HEADSET -> Icons.Filled.BluetoothAudio
        AudioOutputKind.BLUETOOTH_SPEAKER -> Icons.Filled.Speaker
        AudioOutputKind.WIRED_HEADSET -> Icons.Filled.Headphones
        AudioOutputKind.USB_AUDIO -> Icons.Filled.Usb
        else -> Icons.AutoMirrored.Filled.VolumeUp
    }
    val isExternalOutput = activeOutputDevice?.isExternal == true

    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showProviderDialog by remember { mutableStateOf(false) }
    var showManualLyricsDialog by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showAudioOutputDialog by remember { mutableStateOf(false) }

    val coverPalette = LocalCoverPalette.current
    val isMaterialYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null
    val controlAccent = if (isMaterialYou) coverPalette!!.primaryAccent else Color.White
    val m3PlayCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 24.dp else 40.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "m3PlayCorner"
    )
    val m3PlayWidth by animateDpAsState(
        targetValue = if (state.isPlaying) 76.dp else 92.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "m3PlayWidth"
    )
    val scope = rememberCoroutineScope()

    var trackSlideDir by remember { mutableIntStateOf(1) }
    var prevTrackIndex by remember { mutableIntStateOf(state.currentIndex) }
    LaunchedEffect(state.currentIndex, track.videoId) {
        if (state.currentIndex != prevTrackIndex) {
            trackSlideDir = if (state.currentIndex < prevTrackIndex) -1 else 1
            prevTrackIndex = state.currentIndex
        }
    }
    val coverDragX = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    val swipeTrackThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }

    LaunchedEffect(initialSheet) {
        when (initialSheet) {
            PlayerInitialSheet.LYRICS -> {
                showQueueSheet = false
                showLyricsSheet = true
                onConsumeInitialSheet()
            }
            PlayerInitialSheet.QUEUE -> {
                showLyricsSheet = false
                showQueueSheet = true
                onConsumeInitialSheet()
            }
            PlayerInitialSheet.NONE -> {}
        }
    }

    // Registered AFTER NavHost in the composition tree (LIFO), so back ALWAYS collapses
    // an open sheet first, then minimizes the player without popping Biblioteca/Ajustes.
    BackHandler(enabled = true) {
        onCollapse()
    }
    BackHandler(enabled = showLyricsSheet || showQueueSheet || showMoreMenu || showModeMenu || showAudioOutputDialog) {
        when {
            showAudioOutputDialog -> showAudioOutputDialog = false
            showMoreMenu -> showMoreMenu = false
            showModeMenu -> showModeMenu = false
            showLyricsSheet -> showLyricsSheet = false
            showQueueSheet -> showQueueSheet = false
        }
    }

    var lyricsResult by remember { mutableStateOf<LyricsResult?>(null) }
    var lyricsLoading by remember { mutableStateOf(false) }
    var showDelayedLyricsSpinner by remember { mutableStateOf(false) }
    var lyricsError by remember { mutableStateOf<String?>(null) }
    var lyricsOverrideProvider by remember { mutableStateOf<String?>(null) }
    var lyricsReloadTick by remember { mutableIntStateOf(0) }
    var providerCandidates by remember(track.videoId) {
        mutableStateOf(buildInitialProviderCandidates(settings))
    }
    var pendingProviderIds by remember(track.videoId) { mutableStateOf<Set<String>>(emptySet()) }
    var providersProbedForKey by remember(track.videoId) { mutableStateOf<String?>(null) }
    val probingProviders = pendingProviderIds.isNotEmpty()
    var lyricsLoadedVideoId by remember { mutableStateOf<String?>(null) }

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    // System media volume state (synced with hardware buttons)
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeLevel by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat())
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                volumeLevel = cur.toFloat() / maxVolume.toFloat()
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    LaunchedEffect(track.videoId) {
        lyricsOverrideProvider = null
    }

    LaunchedEffect(
        showLyricsSheet,
        track.videoId,
        lyricsOverrideProvider,
        lyricsReloadTick,
        settings.providerOrder,
        settings.enabledProviders,
        settings.preferredLyricsProvider
    ) {
        if (!showLyricsSheet) return@LaunchedEffect
        val reqVideoId = track.videoId
        lyricsLoading = true
        lyricsError = null
        showDelayedLyricsSpinner = false
        val spinnerJob = launch {
            delay(180L)
            if (lyricsLoading && reqVideoId == track.videoId) {
                showDelayedLyricsSpinner = true
            }
        }
        val opts = settings.toLyricsQueryOptions(overrideProvider = lyricsOverrideProvider)
        val res = withContext(Dispatchers.IO) {
            runCatching {
                engine.getLyricsWithOptions(
                    track.videoId,
                    track.title,
                    track.artistDisplay,
                    track.durationMs,
                    opts
                )
            }
        }
        spinnerJob.cancel()
        showDelayedLyricsSpinner = false
        if (reqVideoId == track.videoId) {
            res.onSuccess {
                lyricsResult = it
                lyricsLoadedVideoId = reqVideoId
                lyricsError = null
                lyricsLoading = false
            }.onFailure { err ->
                lyricsResult = null
                lyricsLoadedVideoId = reqVideoId
                lyricsError = err.message ?: "Letra no disponible"
                lyricsLoading = false
            }
        }
    }

    LaunchedEffect(
        showLyricsSheet,
        showProviderDialog,
        settings.preloadLyrics,
        track.videoId,
        lyricsReloadTick,
        settings.providerOrder,
        settings.paxsenixApiKey,
        settings.betterLyricsApiUrl,
        settings.betterLyricsApiKey,
        settings.simpMusicApiUrl
    ) {
        val eagerOpen = showLyricsSheet || showProviderDialog
        if (!eagerOpen && !settings.preloadLyrics) return@LaunchedEffect
        val probeSignature = "${track.videoId}|$lyricsReloadTick|${settings.providerOrder.joinToString(",")}|" +
            "${settings.paxsenixApiKey.isNotBlank()}|${settings.betterLyricsApiUrl}|${settings.betterLyricsApiKey.isNotBlank()}|${settings.simpMusicApiUrl}"
        if (providersProbedForKey == probeSignature) return@LaunchedEffect

        if (!eagerOpen) {
            delay(450L)
        }
        val reqVideoId = track.videoId
        val initial = buildInitialProviderCandidates(settings)
        providerCandidates = initial
        val toProbe = initial.filterNot { it.requiresConfig }.map { it.providerId }
        pendingProviderIds = toProbe.toSet()
        providersProbedForKey = probeSignature

        val fullOpts = settings.toLyricsQueryOptions(overrideProvider = null)
        kotlinx.coroutines.coroutineScope {
            for (pid in toProbe) {
                launch(Dispatchers.IO) {
                    val cand = runCatching {
                        engine.probeLyricsProvider(
                            reqVideoId,
                            track.title,
                            track.artistDisplay,
                            track.durationMs,
                            pid,
                            fullOpts
                        )
                    }.getOrNull()
                    withContext(Dispatchers.Main.immediate) {
                        if (reqVideoId == track.videoId) {
                            if (cand != null) {
                                providerCandidates = providerCandidates.map { existing ->
                                    if (existing.providerId == pid) cand else existing
                                }
                            }
                            pendingProviderIds = pendingProviderIds - pid
                        }
                    }
                }
            }
        }
    }

    val positionMs by positionFlow.collectAsState()
    val duration = state.durationMs.coerceAtLeast(1L)
    val sliderValue = if (isDragging) dragFraction else (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val displayPosMs = if (isDragging) (dragFraction * duration).toLong() else positionMs
    val remainingMs = (duration - displayPosMs).coerceAtLeast(0L)

    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val queueSwipeThresholdPx = with(density) { 75.dp.toPx() }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }
    val visualOffsetY by animateFloatAsState(
        targetValue = dragDeltaY.coerceAtLeast(0f),
        label = "playerDragOffset"
    )

    val glass = settings.liquidGlassEnabled
    val blurDp = settings.liquidGlassBlurDp
    val transparency = settings.liquidGlassTransparency
    val activeHaze = if (glass) playerHazeState else null

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, visualOffsetY.roundToInt()) }
            .pointerInput(dismissThresholdPx, queueSwipeThresholdPx, showLyricsSheet, showQueueSheet) {
                if (showLyricsSheet || showQueueSheet) return@pointerInput
                detectVerticalDragGestures(
                    onDragStart = { dragDeltaY = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragDeltaY += dragAmount
                    },
                    onDragEnd = {
                        when {
                            dragDeltaY > dismissThresholdPx -> {
                                dragDeltaY = 0f
                                onCollapse()
                            }
                            dragDeltaY < -queueSwipeThresholdPx -> {
                                dragDeltaY = 0f
                                showQueueSheet = true
                            }
                            else -> {
                                dragDeltaY = 0f
                            }
                        }
                    },
                    onDragCancel = { dragDeltaY = 0f }
                )
            }
            .background(YtBlack)
    ) {
        val hFrac = settings.coverHeightFraction.coerceIn(0.45f, 0.68f)
        val wMult = (hFrac * 2.07f).coerceIn(0.92f, 1.42f)
        val heroHeight = minOf(maxWidth * wMult, maxHeight * hFrac)

        // Source layer for real-time Haze backdrop sampling across all player glass controls & sheets
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (glass) Modifier.liquidGlassSource(playerHazeState) else Modifier)
        ) {
            CompositionLocalProvider(
                LocalActiveHazeSource provides (if (glass) playerHazeState else null)
            ) {
            BlurredAlbumBackdrop(
                artworkUrl = track.thumbnailUrl,
                backdropBlurPercent = settings.backdropBlurPercent,
                transparency = transparency,
                liquidGlassEnabled = glass,
                modifier = Modifier.fillMaxSize()
            )
            if (settings.coverStyle == CoverStyle.APPLE_FULL_BLEED) {
                AnimatedContent(
                    targetState = track.videoId to track.thumbnailUrl,
                    contentKey = { it.first },
                    transitionSpec = {
                        (fadeIn(tween(320, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { trackSlideDir * (it / 8) }) togetherWith
                            (fadeOut(tween(260, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -trackSlideDir * (it / 8) })
                    },
                    label = "appleCoverSwitch",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            translationX = coverDragX.value
                            alpha = (1f - (abs(coverDragX.value) / 900f)).coerceIn(0.68f, 1f)
                        }
                        .pointerInput(track.videoId, swipeTrackThresholdPx) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch { coverDragX.snapTo(coverDragX.value + dragAmount) }
                                },
                                onDragEnd = {
                                    when {
                                        coverDragX.value < -swipeTrackThresholdPx -> {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            trackSlideDir = 1
                                            onSkipNext()
                                            scope.launch { coverDragX.snapTo(0f) }
                                        }
                                        coverDragX.value > swipeTrackThresholdPx -> {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            trackSlideDir = -1
                                            onSkipPrevious()
                                            scope.launch { coverDragX.snapTo(0f) }
                                        }
                                        else -> {
                                            scope.launch {
                                                coverDragX.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium))
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        coverDragX.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium))
                                    }
                                }
                            )
                        }
                ) { (_, artUrl) ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        AppleFullBleedCover(
                            artworkUrl = artUrl,
                            backdropBlurPercent = settings.backdropBlurPercent,
                            heroHeight = heroHeight,
                            coverFadeIntensity = settings.coverFadeIntensity
                        )
                        val appleMotionSource = localAnimatedCoverPath ?: animatedArtwork?.tallVideoUrl ?: animatedArtwork?.squareVideoUrl
                        if (settings.animatedCoversEnabled && perf.allowAnimatedCovers && !appleMotionSource.isNullOrBlank()) {
                            AnimatedAlbumCoverLayer(
                                mediaSource = appleMotionSource,
                                isActive = isVisible && state.isPlaying && !showLyricsSheet && !showQueueSheet,
                                fadeBottomAppleStyle = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(heroHeight)
                                    .align(Alignment.TopCenter)
                            )
                        }
                    }
                }
            }
            }
        }

        if (settings.coverStyle == CoverStyle.APPLE_FULL_BLEED) {
            // Top floating Liquid Glass drag handle pill
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
                    .width(48.dp)
                    .height(5.dp)
                    .liquidGlass(
                        enabled = glass,
                        shape = CircleShape,
                        hazeState = activeHaze,
                        blurDp = blurDp,
                        transparency = transparency,
                        elevated = true,
                        borderWidth = 0.8.dp,
                        fallbackColor = Color.White.copy(alpha = 0.45f)
                    )
                    .clickable(onClick = onCollapse)
            )

            // Seamless rimless Apple Music lower controls floating over the progressive-blur cover
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.12f),
                            1.0f to Color.Black.copy(alpha = 0.22f)
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = track.videoId to Triple(track.title, track.artistDisplay, track.artists.firstOrNull()?.browseId),
                        contentKey = { it.first },
                        transitionSpec = {
                            (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                                slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { trackSlideDir * (it / 10) }) togetherWith
                                (fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                    slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -trackSlideDir * (it / 10) })
                        },
                        label = "appleTitleAnim",
                        modifier = Modifier.weight(1f)
                    ) { (_, info) ->
                        Column {
                            Text(
                                text = info.first,
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            val artistId = info.third
                            Text(
                                text = info.second,
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (artistId != null) Modifier.clickable {
                                    onCollapse()
                                    onOpenArtist(artistId)
                                } else Modifier
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .liquidGlass(
                                enabled = glass,
                                shape = CircleShape,
                                hazeState = activeHaze,
                                blurDp = blurDp,
                                transparency = transparency,
                                elevated = true,
                                fallbackColor = Color.White.copy(alpha = 0.16f)
                            )
                            .clickable(onClick = onToggleLike),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isCurrentLiked) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "Favorito",
                            tint = if (state.isCurrentLiked) Color(0xFFFFD54F) else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .liquidGlass(
                                enabled = glass,
                                shape = CircleShape,
                                hazeState = activeHaze,
                                blurDp = blurDp,
                                transparency = transparency,
                                elevated = true,
                                fallbackColor = Color.White.copy(alpha = 0.16f)
                            )
                            .clickable { showMoreMenu = !showMoreMenu },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreHoriz,
                            contentDescription = "Más opciones",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (state.errorMessage != null) {
                    Text(
                        text = state.errorMessage,
                        color = Color(0xFFFF8A80),
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column {
                    LiquidGlassSlider(
                        value = sliderValue,
                        onValueChange = {
                            isDragging = true
                            dragFraction = it
                        },
                        onValueChangeFinished = {
                            isDragging = false
                            onSeekTo((dragFraction * duration).toLong())
                        },
                        glassEnabled = glass,
                        transparency = transparency,
                        accentColor = controlAccent,
                        expressiveM3 = isMaterialYou,
                        inactiveTrackColor = if (isMaterialYou) coverPalette!!.primaryContainer.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            formatTimeMs(displayPosMs),
                            color = Color.White.copy(alpha = 0.74f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (settings.showQualityBadge && !state.streamQualityLabel.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .liquidGlass(
                                        enabled = glass,
                                        shape = RoundedCornerShape(10.dp),
                                        hazeState = activeHaze,
                                        blurDp = blurDp,
                                        transparency = transparency,
                                        elevated = true,
                                        borderWidth = 0.8.dp
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = state.streamQualityLabel,
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.4.sp
                                )
                            }
                        }
                        Text(
                            "-${formatTimeMs(remainingMs)}",
                            color = Color.White.copy(alpha = 0.74f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val prevMod = if (isMaterialYou) {
                        Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(coverPalette!!.primaryContainer.copy(alpha = 0.65f))
                    } else {
                        Modifier
                            .size(56.dp)
                            .liquidGlass(
                                enabled = glass,
                                shape = CircleShape,
                                hazeState = activeHaze,
                                blurDp = blurDp,
                                transparency = transparency,
                                elevated = false,
                                fallbackColor = Color.Transparent
                            )
                    }
                    Box(
                        modifier = prevMod.clickable {
                            trackSlideDir = -1
                            onSkipPrevious()
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = "Anterior", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    val playBoxMod = if (isMaterialYou) {
                        Modifier
                            .width(m3PlayWidth)
                            .height(72.dp)
                            .clip(RoundedCornerShape(m3PlayCorner))
                            .background(coverPalette!!.primaryAccent)
                    } else {
                        Modifier
                            .size(74.dp)
                            .liquidGlass(
                                enabled = glass,
                                shape = CircleShape,
                                hazeState = activeHaze,
                                blurDp = blurDp,
                                transparency = transparency,
                                elevated = true,
                                borderWidth = 1.3.dp,
                                fallbackColor = Color.White.copy(alpha = 0.18f)
                            )
                    }
                    Box(
                        modifier = playBoxMod.clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        val playTint = if (isMaterialYou) coverPalette!!.onPrimary else Color.White
                        if (state.isBuffering) {
                            CircularProgressIndicator(
                                color = playTint,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(30.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Reproducir / Pausar",
                                tint = playTint,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                    val nextMod = if (isMaterialYou) {
                        Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(coverPalette!!.primaryContainer.copy(alpha = 0.65f))
                    } else {
                        Modifier
                            .size(56.dp)
                            .liquidGlass(
                                enabled = glass,
                                shape = CircleShape,
                                hazeState = activeHaze,
                                blurDp = blurDp,
                                transparency = transparency,
                                elevated = false,
                                fallbackColor = Color.Transparent
                            )
                    }
                    Box(
                        modifier = nextMod.clickable {
                            trackSlideDir = 1
                            onSkipNext()
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "Siguiente", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }

                if (settings.showVolumeSlider) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(
                                enabled = glass,
                                shape = RoundedCornerShape(18.dp),
                                hazeState = activeHaze,
                                blurDp = blurDp,
                                transparency = transparency,
                                elevated = false,
                                borderWidth = 0.8.dp,
                                fallbackColor = Color.Transparent
                            )
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeDown,
                            contentDescription = "Volumen bajo",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                        LiquidGlassSlider(
                            value = volumeLevel,
                            onValueChange = { frac ->
                                volumeLevel = frac
                                val targetVol = (frac * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                            },
                            glassEnabled = glass,
                            transparency = transparency,
                            accentColor = controlAccent,
                            expressiveM3 = isMaterialYou,
                            inactiveTrackColor = if (isMaterialYou) coverPalette!!.primaryContainer.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp)
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Volumen alto",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            enabled = glass,
                            shape = if (isMaterialYou) CircleShape else RoundedCornerShape(26.dp),
                            hazeState = activeHaze,
                            blurDp = blurDp,
                            transparency = transparency,
                            elevated = true,
                            borderWidth = 1.0.dp,
                            fallbackColor = if (isMaterialYou) coverPalette!!.primaryContainer.copy(alpha = 0.62f)
                            else Color.White.copy(alpha = 0.10f)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activePillBg = if (isMaterialYou) coverPalette!!.primaryAccent.copy(alpha = 0.28f)
                    else Color.White.copy(alpha = 0.22f)
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (showLyricsSheet) activePillBg else Color.Transparent)
                            .clickable { showLyricsSheet = true }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Lyrics,
                            contentDescription = "Letra",
                            tint = if (showLyricsSheet) Color.White else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isExternalOutput) activePillBg else Color.Transparent)
                            .clickable { showAudioOutputDialog = true }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            outputIcon,
                            contentDescription = "Salida de audio",
                            tint = if (isExternalOutput) controlAccent else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    val activeMode = state.shuffleEnabled || state.repeatMode != RepeatMode.OFF
                    val modeIcon = when {
                        state.repeatMode == RepeatMode.ONE -> Icons.Filled.RepeatOne
                        state.repeatMode == RepeatMode.ALL -> Icons.Filled.Repeat
                        else -> Icons.Filled.Shuffle
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (activeMode) activePillBg else Color.Transparent)
                            .clickable { showModeMenu = !showModeMenu }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            modeIcon,
                            contentDescription = "Modo de reproducción",
                            tint = if (activeMode) Color.White else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (showQueueSheet) activePillBg else Color.Transparent)
                            .clickable { showQueueSheet = true }
                            .padding(horizontal = 15.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "A continuación",
                            tint = if (showQueueSheet) Color.White else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(23.dp)
                        )
                        if (state.queue.size > 1) {
                            Text(
                                text = "${state.queue.size}",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        } else {
            // Classic rounded-square artwork layout with full Haze Liquid Glass header & console
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(4.5.dp)
                        .liquidGlass(
                            enabled = glass,
                            shape = CircleShape,
                            hazeState = activeHaze,
                            blurDp = blurDp,
                            transparency = transparency,
                            elevated = true,
                            borderWidth = 0.75.dp,
                            fallbackColor = Color.White.copy(alpha = 0.35f)
                        )
                        .clickable(onClick = onCollapse)
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            enabled = glass,
                            shape = RoundedCornerShape(24.dp),
                            hazeState = activeHaze,
                            blurDp = blurDp,
                            transparency = transparency,
                            elevated = true,
                            fallbackColor = Color.White.copy(alpha = 0.08f)
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCollapse) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Minimizar", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "REPRODUCIENDO",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { showAudioOutputDialog = true }) {
                        Icon(
                            outputIcon,
                            contentDescription = "Salida de audio",
                            tint = if (isExternalOutput) controlAccent else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = { showQueueSheet = true }) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Cola", tint = Color.White)
                    }
                }

                Spacer(Modifier.weight(0.5f))

                val coverShape = if (isMaterialYou) RoundedCornerShape(34.dp) else RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .aspectRatio(1f)
                        .graphicsLayer {
                            translationX = coverDragX.value
                            alpha = (1f - (abs(coverDragX.value) / 900f)).coerceIn(0.68f, 1f)
                        }
                        .pointerInput(track.videoId, swipeTrackThresholdPx) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch { coverDragX.snapTo(coverDragX.value + dragAmount) }
                                },
                                onDragEnd = {
                                    when {
                                        coverDragX.value < -swipeTrackThresholdPx -> {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            trackSlideDir = 1
                                            onSkipNext()
                                            scope.launch { coverDragX.snapTo(0f) }
                                        }
                                        coverDragX.value > swipeTrackThresholdPx -> {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            trackSlideDir = -1
                                            onSkipPrevious()
                                            scope.launch { coverDragX.snapTo(0f) }
                                        }
                                        else -> {
                                            scope.launch {
                                                coverDragX.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium))
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        coverDragX.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium))
                                    }
                                }
                            )
                        }
                        .clip(coverShape)
                        .background(YtSurfaceVariant)
                        .border(
                            width = if (glass) 1.2.dp else 0.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (glass) (0.30f + 0.35f * transparency) else 0f),
                                    Color.White.copy(alpha = if (glass) 0.12f else 0f),
                                    Color.White.copy(alpha = if (glass) (0.18f + 0.22f * transparency) else 0f)
                                )
                            ),
                            shape = coverShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = track.videoId to track.thumbnailUrl,
                        contentKey = { it.first },
                        transitionSpec = {
                            (fadeIn(tween(300)) + slideInHorizontally(tween(300)) { trackSlideDir * (it / 6) }) togetherWith
                                (fadeOut(tween(220)) + slideOutHorizontally(tween(220)) { -trackSlideDir * (it / 6) })
                        },
                        label = "classicCoverSwitch",
                        modifier = Modifier.fillMaxSize()
                    ) { (_, artUrl) ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (!artUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = artUrl,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.MusicNote, null, tint = YtTextSecondary, modifier = Modifier.size(88.dp))
                                }
                            }
                            val squareMotionSource = localAnimatedCoverPath ?: animatedArtwork?.squareVideoUrl ?: animatedArtwork?.tallVideoUrl
                            if (settings.animatedCoversEnabled && perf.allowAnimatedCovers && !squareMotionSource.isNullOrBlank()) {
                                AnimatedAlbumCoverLayer(
                                    mediaSource = squareMotionSource,
                                    isActive = isVisible && state.isPlaying && !showLyricsSheet && !showQueueSheet,
                                    fadeBottomAppleStyle = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(0.5f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            enabled = glass,
                            shape = if (isMaterialYou) RoundedCornerShape(34.dp) else RoundedCornerShape(30.dp),
                            hazeState = activeHaze,
                            blurDp = blurDp,
                            transparency = transparency,
                            elevated = false,
                            borderWidth = 1.15.dp,
                            fallbackColor = if (isMaterialYou) coverPalette!!.primaryContainer.copy(alpha = 0.62f)
                            else Color.Black.copy(alpha = 0.42f)
                        )
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = YtTextPrimary,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            val artistId = track.artists.firstOrNull()?.browseId
                            Text(
                                text = track.artistDisplay,
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (artistId != null) Modifier.clickable {
                                    onCollapse()
                                    onOpenArtist(artistId)
                                } else Modifier
                            )
                            if (settings.showQualityBadge && !state.streamQualityLabel.isNullOrBlank()) {
                                Spacer(Modifier.height(5.dp))
                                Box(
                                    modifier = Modifier
                                        .liquidGlass(
                                            enabled = glass,
                                            shape = RoundedCornerShape(10.dp),
                                            hazeState = null,
                                            transparency = transparency,
                                            elevated = true,
                                            borderWidth = 0.8.dp
                                        )
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = state.streamQualityLabel,
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .liquidGlass(
                                    enabled = glass,
                                    shape = CircleShape,
                                    hazeState = null,
                                    transparency = transparency,
                                    elevated = true,
                                    fallbackColor = Color.Transparent
                                )
                                .clickable(onClick = onToggleLike),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isCurrentLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Me gusta",
                                tint = if (state.isCurrentLiked) YtRed else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        if (settings.downloadsEnabled) {
                            val isDownloaded = currentDownload?.status == DownloadStatus.COMPLETED
                            val isActiveDl = currentDownload?.status == DownloadStatus.QUEUED ||
                                currentDownload?.status == DownloadStatus.DOWNLOADING
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .liquidGlass(
                                        enabled = glass,
                                        shape = CircleShape,
                                        hazeState = null,
                                        transparency = transparency,
                                        elevated = true,
                                        fallbackColor = Color.Transparent
                                    )
                                    .clickable {
                                        if (currentDownload == null || currentDownload.origin == DownloadOrigin.AUTO) {
                                            onDownloadTrack(track)
                                        } else {
                                            onRemoveDownload(track.videoId)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isActiveDl) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(
                                        imageVector = if (isDownloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                                        contentDescription = if (isDownloaded) "Descargada" else "Descargar",
                                        tint = if (isDownloaded) Color(0xFF69F0AE) else Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .liquidGlass(
                                    enabled = glass,
                                    shape = CircleShape,
                                    hazeState = null,
                                    transparency = transparency,
                                    elevated = true,
                                    fallbackColor = Color.Transparent
                                )
                                .clickable { onAddToPlaylist(track) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Añadir a playlist",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (state.errorMessage != null) {
                        Text(
                            text = state.errorMessage,
                            color = Color(0xFFFF8A80),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Column {
                        LiquidGlassSlider(
                            value = sliderValue,
                            onValueChange = {
                                isDragging = true
                                dragFraction = it
                            },
                            onValueChangeFinished = {
                                isDragging = false
                                onSeekTo((dragFraction * duration).toLong())
                            },
                            glassEnabled = glass,
                            transparency = transparency,
                            accentColor = controlAccent,
                            expressiveM3 = isMaterialYou,
                            inactiveTrackColor = if (isMaterialYou) coverPalette!!.primaryContainer.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(formatTimeMs(displayPosMs), color = Color.White.copy(alpha = 0.74f), fontSize = 11.sp)
                            Text("-${formatTimeMs(remainingMs)}", color = Color.White.copy(alpha = 0.74f), fontSize = 11.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onToggleShuffle) {
                            Icon(
                                imageVector = Icons.Filled.Shuffle,
                                contentDescription = "Aleatorio",
                                tint = if (state.shuffleEnabled) YtRed else Color.White.copy(alpha = 0.75f)
                            )
                        }
                        val classicPrevMod = if (isMaterialYou) {
                            Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(coverPalette!!.primaryContainer.copy(alpha = 0.65f))
                        } else {
                            Modifier
                                .size(50.dp)
                                .liquidGlass(
                                    enabled = glass,
                                    shape = CircleShape,
                                    hazeState = null,
                                    transparency = transparency,
                                    fallbackColor = Color.Transparent
                                )
                        }
                        Box(
                            modifier = classicPrevMod.clickable(onClick = onSkipPrevious),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Anterior", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                        val classicPlayMod = if (isMaterialYou) {
                            Modifier
                                .width(m3PlayWidth)
                                .height(70.dp)
                                .clip(RoundedCornerShape(m3PlayCorner))
                                .background(coverPalette!!.primaryAccent)
                        } else {
                            Modifier
                                .size(70.dp)
                                .liquidGlass(
                                    enabled = glass,
                                    shape = CircleShape,
                                    hazeState = null,
                                    transparency = transparency,
                                    elevated = true,
                                    borderWidth = 1.3.dp,
                                    fallbackColor = Color.White
                                )
                        }
                        Box(
                            modifier = classicPlayMod.clickable(onClick = onTogglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            val iconTint = when {
                                isMaterialYou -> coverPalette!!.onPrimary
                                glass -> Color.White
                                else -> YtBlack
                            }
                            if (state.isBuffering) {
                                CircularProgressIndicator(color = iconTint, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                            } else {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = "Reproducir / Pausar",
                                    tint = iconTint,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }
                        val classicNextMod = if (isMaterialYou) {
                            Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(coverPalette!!.primaryContainer.copy(alpha = 0.65f))
                        } else {
                            Modifier
                                .size(50.dp)
                                .liquidGlass(
                                    enabled = glass,
                                    shape = CircleShape,
                                    hazeState = null,
                                    transparency = transparency,
                                    fallbackColor = Color.Transparent
                                )
                        }
                        Box(
                            modifier = classicNextMod.clickable(onClick = onSkipNext),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = "Siguiente", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                        IconButton(onClick = onCycleRepeat) {
                            val icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat
                            val tint = if (state.repeatMode != RepeatMode.OFF) YtRed else Color.White.copy(alpha = 0.75f)
                            Icon(imageVector = icon, contentDescription = "Repetir", tint = tint)
                        }
                    }

                    if (settings.showVolumeSlider) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    enabled = glass,
                                    shape = RoundedCornerShape(18.dp),
                                    hazeState = null,
                                    transparency = transparency,
                                    borderWidth = 0.8.dp,
                                    fallbackColor = Color.Transparent
                                )
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeDown,
                                contentDescription = "Volumen bajo",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                            LiquidGlassSlider(
                                value = volumeLevel,
                                onValueChange = { frac ->
                                    volumeLevel = frac
                                    val targetVol = (frac * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                },
                                glassEnabled = glass,
                                transparency = transparency,
                                accentColor = controlAccent,
                                expressiveM3 = isMaterialYou,
                                inactiveTrackColor = if (isMaterialYou) coverPalette!!.primaryContainer.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp)
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Volumen alto",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .liquidGlass(
                                    enabled = glass,
                                    shape = if (isMaterialYou) CircleShape else RoundedCornerShape(22.dp),
                                    hazeState = null,
                                    transparency = transparency,
                                    elevated = true,
                                    fallbackColor = if (isMaterialYou) coverPalette!!.primaryContainer.copy(alpha = 0.72f) else YtSurfaceVariant.copy(alpha = 0.75f)
                                )
                                .clickable { showQueueSheet = true }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cola (${state.queue.size})", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .liquidGlass(
                                    enabled = glass,
                                    shape = if (isMaterialYou) CircleShape else RoundedCornerShape(22.dp),
                                    hazeState = null,
                                    transparency = transparency,
                                    elevated = true,
                                    fallbackColor = if (isMaterialYou) coverPalette!!.primaryContainer.copy(alpha = 0.72f) else YtSurfaceVariant.copy(alpha = 0.75f)
                                )
                                .clickable { showLyricsSheet = true }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.Lyrics, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Letra", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        // --- Flicker-free Liquid Glass Lyrics Sheet with nested-scroll swipe-down dismiss ---
        LiquidGlassOverlaySheet(
            visible = showLyricsSheet,
            artworkUrl = track.thumbnailUrl,
            settings = settings,
            fallbackColor = if (isMaterialYou) lerp(YtSurface, coverPalette!!.surfaceTint, 0.55f) else YtSurface,
            horizontalPadding = 20.dp,
            onDismiss = { showLyricsSheet = false },
            header = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = track.videoId to Pair(track.title, track.artistDisplay),
                        contentKey = { it.first },
                        transitionSpec = {
                            (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { trackSlideDir * (it / 12) }) togetherWith
                                fadeOut(tween(150))
                        },
                        label = "lyricsHeaderAnim",
                        modifier = Modifier.weight(1f)
                    ) { (_, info) ->
                        Column {
                            Text(
                                text = info.first,
                                color = YtTextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = info.second,
                                color = Color.White.copy(alpha = 0.74f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    val badgeText = when {
                        lyricsLoading && showDelayedLyricsSpinner -> "Buscando..."
                        lyricsResult != null -> {
                            val lr = lyricsResult!!
                            when {
                                lr.isWordSynced -> "Karaoke • ${lr.source}"
                                lr.isSynced -> "Sync • ${lr.source}"
                                else -> lr.source
                            }
                        }
                        lyricsOverrideProvider != null -> ALL_LYRICS_PROVIDERS.firstOrNull { it.id == lyricsOverrideProvider }?.displayName ?: "Fuente"
                        else -> "Fuente"
                    }
                    Box(
                        modifier = Modifier
                            .liquidGlass(
                                enabled = glass,
                                shape = RoundedCornerShape(14.dp),
                                hazeState = null,
                                transparency = transparency,
                                elevated = true,
                                borderWidth = 0.9.dp
                            )
                            .clickable { showProviderDialog = true }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = if (lyricsResult?.isWordSynced == true) Color(0xFFFFD54F)
                            else if (lyricsResult?.isSynced == true) Color.White
                            else YtTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .liquidGlass(
                                enabled = glass,
                                shape = CircleShape,
                                hazeState = null,
                                transparency = transparency,
                                elevated = true,
                                borderWidth = 0.8.dp
                            )
                            .clickable {
                                engine.clearLyricsCache()
                                providersProbedForKey = null
                                providerCandidates = buildInitialProviderCandidates(settings)
                                lyricsReloadTick++
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Recargar letra",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        ) {
            val displayStateKey = when {
                showDelayedLyricsSpinner && lyricsResult == null -> "loading"
                lyricsResult != null -> "res_${lyricsLoadedVideoId}_${lyricsResult!!.source}_${lyricsResult!!.lines.size}"
                lyricsError != null -> "err_${lyricsLoadedVideoId}_$lyricsError"
                else -> "idle"
            }
            AnimatedContent(
                targetState = displayStateKey,
                transitionSpec = {
                    (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 20 }) togetherWith
                        fadeOut(tween(180))
                },
                label = "lyricsBodySwitch",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { _ ->
                when {
                    showDelayedLyricsSpinner && lyricsResult == null -> CenteredLoading(modifier = Modifier.fillMaxSize())
                    lyricsResult != null -> {
                        val lr = lyricsResult!!
                        val useWordSync = lr.isWordSynced && settings.wordByWordKaraoke
                        var smoothPosMs by remember(track.videoId) { mutableLongStateOf(getCurrentPositionMs()) }
                        val latestExternalPos by rememberUpdatedState(positionMs)

                        LaunchedEffect(lr.isSynced, state.isPlaying, track.videoId) {
                            var anchorMediaMs = getCurrentPositionMs()
                            var anchorWallMs = SystemClock.elapsedRealtime()
                            var lastExternalSeen = latestExternalPos
                            smoothPosMs = anchorMediaMs
                            if (lr.isSynced && state.isPlaying) {
                                var lastResyncWallMs = anchorWallMs
                                while (isActive) {
                                    if (perf.lyricTickIntervalMs > 0L) {
                                        delay(perf.lyricTickIntervalMs)
                                    } else {
                                        withFrameNanos { }
                                    }
                                    val nowWall = SystemClock.elapsedRealtime()
                                    val extPos = latestExternalPos
                                    if (abs(extPos - lastExternalSeen) > 240L) {
                                        lastExternalSeen = extPos
                                        anchorMediaMs = extPos
                                        anchorWallMs = nowWall
                                        lastResyncWallMs = nowWall
                                        smoothPosMs = extPos
                                        continue
                                    }
                                    lastExternalSeen = extPos

                                    if (nowWall - lastResyncWallMs >= 240L) {
                                        val actual = getCurrentPositionMs()
                                        val predicted = anchorMediaMs + (nowWall - anchorWallMs)
                                        val drift = actual - predicted
                                        anchorMediaMs = if (abs(drift) > 200L) {
                                            actual
                                        } else {
                                            (predicted + (drift * 0.35f).toLong()).coerceAtLeast(smoothPosMs)
                                        }
                                        anchorWallMs = nowWall
                                        lastResyncWallMs = nowWall
                                    }
                                    val nextPos = anchorMediaMs + (nowWall - anchorWallMs)
                                    smoothPosMs = if (abs(nextPos - smoothPosMs) > 200L) {
                                        nextPos
                                    } else {
                                        maxOf(smoothPosMs, nextPos)
                                    }
                                }
                            }
                        }
                        LaunchedEffect(positionMs) {
                            if (!lr.isSynced || !state.isPlaying || abs(positionMs - smoothPosMs) > 240L) {
                                smoothPosMs = positionMs
                            }
                        }

                        val listState = rememberLazyListState()
                        var lastUserScrollMs by remember(lyricsLoadedVideoId) { mutableLongStateOf(0L) }
                        val userScrollTracker = remember {
                            object : NestedScrollConnection {
                                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                    if (source == NestedScrollSource.UserInput) {
                                        lastUserScrollMs = SystemClock.elapsedRealtime()
                                    }
                                    return Offset.Zero
                                }
                            }
                        }
                        LaunchedEffect(lyricsLoadedVideoId) {
                            runCatching { listState.scrollToItem(0) }
                        }
                        val activeIdx by remember(lr) {
                            derivedStateOf {
                                if (lr.isSynced) {
                                    val probeMs = smoothPosMs + 95L
                                    lr.lines.indexOfLast {
                                        (it.timeMs?.toLong() ?: Long.MAX_VALUE) <= probeMs
                                    }
                                } else {
                                    -1
                                }
                            }
                        }

                        LaunchedEffect(activeIdx) {
                            if (!lr.isSynced || activeIdx < 0) return@LaunchedEffect
                            if (SystemClock.elapsedRealtime() - lastUserScrollMs < 2_200L) return@LaunchedEffect
                            val layoutInfo = listState.layoutInfo
                            val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
                            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeIdx }
                            if (visibleItem != null && viewportHeight > 0) {
                                val targetTop = (viewportHeight * 0.27f).roundToInt()
                                val delta = (visibleItem.offset - targetTop).toFloat()
                                if (abs(delta) > 6f) {
                                    runCatching {
                                        listState.animateScrollBy(
                                            value = delta,
                                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                                        )
                                    }
                                }
                            } else {
                                val anchorOffset = if (viewportHeight > 0) -(viewportHeight * 0.25f).roundToInt() else 0
                                runCatching {
                                    listState.animateScrollToItem(activeIdx.coerceAtLeast(0), anchorOffset)
                                }
                            }
                        }

                        val fontCfg = settings.lyricsFontSize
                        val inactiveScale = (fontCfg.normalSp / fontCfg.activeSp).coerceIn(0.82f, 0.92f)
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(userScrollTracker),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = lr.lines,
                                key = { idx, line -> "lyr_${idx}_${line.timeMs ?: 0UL}" }
                            ) { idx, line ->
                                val isActive = lr.isSynced && idx == activeIdx
                                val isPast = lr.isSynced && activeIdx >= 0 && idx < activeIdx
                                val lineTime = line.timeMs
                                SyncedLyricLineRow(
                                    line = line,
                                    isSynced = lr.isSynced,
                                    isActive = isActive,
                                    isPast = isPast,
                                    useWordSync = useWordSync,
                                    allowGlow = perf.allowKaraokeGlow,
                                    posMsProvider = { smoothPosMs },
                                    activeFontSizeSp = fontCfg.activeSp,
                                    lineHeightSp = fontCfg.lineHeightSp,
                                    inactiveScale = inactiveScale,
                                    glass = glass,
                                    transparency = transparency,
                                    isMaterialYou = isMaterialYou,
                                    m3HighlightColor = coverPalette?.primaryContainer ?: Color.White,
                                    onSeek = if (lr.isSynced && lineTime != null) {
                                        {
                                            lastUserScrollMs = 0L
                                            onSeekTo(lineTime.toLong())
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                    lyricsError != null -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(lyricsError!!, color = Color.White.copy(alpha = 0.74f), fontSize = 15.sp)
                            OutlinedButton(onClick = { showManualLyricsDialog = true }) {
                                Icon(Icons.Filled.Search, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Buscar letra manualmente", color = Color.White)
                            }
                        }
                    }
                    else -> CenteredLoading(modifier = Modifier.fillMaxSize())
                }
            }
        }

        // --- Provider Status Picker Dialog ---
        // --- In-tree Liquid Glass / Material You More Options Popover (samples live playerHazeState) ---
        if (showMoreMenu) {
            AdaptivePlayerPopoverOverlay(
                settings = settings,
                hazeState = activeHaze,
                alignment = Alignment.BottomEnd,
                paddingBottom = 276.dp,
                paddingHorizontal = 24.dp,
                onDismiss = { showMoreMenu = false }
            ) {
                PlayerPopoverRow(
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    label = "Añadir a playlist",
                    glass = glass,
                    isMaterialYou = isMaterialYou,
                    accent = if (isMaterialYou) coverPalette!!.primaryAccent else Color.White,
                    onClick = { showMoreMenu = false; onAddToPlaylist(track) }
                )
                if (settings.downloadsEnabled) {
                    when {
                        currentDownload == null -> {
                            PlayerPopoverRow(
                                icon = Icons.Filled.Download,
                                label = "Descargar (offline completo)",
                                glass = glass,
                                isMaterialYou = isMaterialYou,
                                accent = if (isMaterialYou) coverPalette!!.primaryAccent else Color.White,
                                onClick = { showMoreMenu = false; onDownloadTrack(track) }
                            )
                        }
                        currentDownload.origin == DownloadOrigin.AUTO -> {
                            PlayerPopoverRow(
                                icon = Icons.Filled.DownloadDone,
                                label = "Guardar como descarga propia",
                                tint = if (isMaterialYou) coverPalette!!.primaryAccent else Color(0xFF69F0AE),
                                glass = glass,
                                isMaterialYou = isMaterialYou,
                                accent = if (isMaterialYou) coverPalette!!.primaryAccent else Color(0xFF69F0AE),
                                onClick = { showMoreMenu = false; onDownloadTrack(track) }
                            )
                            PlayerPopoverRow(
                                icon = Icons.Filled.Delete,
                                label = "Eliminar descarga",
                                tint = Color(0xFFFF6E6E),
                                glass = glass,
                                isMaterialYou = isMaterialYou,
                                accent = Color(0xFFFF6E6E),
                                onClick = { showMoreMenu = false; onRemoveDownload(track.videoId) }
                            )
                        }
                        else -> {
                            PlayerPopoverRow(
                                icon = Icons.Filled.Delete,
                                label = "Eliminar descarga",
                                tint = Color(0xFFFF6E6E),
                                glass = glass,
                                isMaterialYou = isMaterialYou,
                                accent = Color(0xFFFF6E6E),
                                onClick = { showMoreMenu = false; onRemoveDownload(track.videoId) }
                            )
                        }
                    }
                }
                val curAlbumId = track.albumBrowseId
                if (!curAlbumId.isNullOrBlank()) {
                    PlayerPopoverRow(
                        icon = Icons.Filled.Album,
                        label = "Ir al álbum",
                        glass = glass,
                        isMaterialYou = isMaterialYou,
                        accent = if (isMaterialYou) coverPalette!!.primaryAccent else Color.White,
                        onClick = { showMoreMenu = false; onCollapse(); onOpenAlbum(curAlbumId) }
                    )
                }
                val artistId = track.artists.firstOrNull()?.browseId
                if (artistId != null) {
                    PlayerPopoverRow(
                        icon = Icons.Filled.Person,
                        label = "Ir al artista",
                        glass = glass,
                        isMaterialYou = isMaterialYou,
                        accent = if (isMaterialYou) coverPalette!!.primaryAccent else Color.White,
                        onClick = { showMoreMenu = false; onCollapse(); onOpenArtist(artistId) }
                    )
                }
                PlayerPopoverRow(
                    icon = Icons.Filled.Lyrics,
                    label = "Ver letra",
                    glass = glass,
                    isMaterialYou = isMaterialYou,
                    accent = if (isMaterialYou) coverPalette!!.primaryAccent else Color.White,
                    onClick = { showMoreMenu = false; showLyricsSheet = true }
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
                PlayerPopoverRow(
                    icon = Icons.Filled.KeyboardArrowDown,
                    label = "Minimizar",
                    glass = glass,
                    isMaterialYou = isMaterialYou,
                    accent = if (isMaterialYou) coverPalette!!.primaryAccent else Color.White,
                    onClick = { showMoreMenu = false; onCollapse() }
                )
            }
        }

        // --- In-tree Shuffle / Repeat Mode Popover (samples live playerHazeState) ---
        if (showModeMenu) {
            AdaptivePlayerPopoverOverlay(
                settings = settings,
                hazeState = activeHaze,
                alignment = Alignment.BottomCenter,
                paddingBottom = 86.dp,
                paddingHorizontal = 32.dp,
                onDismiss = { showModeMenu = false }
            ) {
                PlayerPopoverRow(
                    icon = Icons.Filled.Shuffle,
                    label = if (state.shuffleEnabled) "Aleatorio: Activado" else "Aleatorio: Desactivado",
                    tint = if (state.shuffleEnabled) (if (isMaterialYou) coverPalette!!.primaryAccent else YtRed) else Color.White,
                    glass = glass,
                    isMaterialYou = isMaterialYou,
                    accent = if (state.shuffleEnabled) (if (isMaterialYou) coverPalette!!.primaryAccent else YtRed) else Color.White,
                    onClick = { onToggleShuffle(); showModeMenu = false }
                )
                val repeatLabel = when (state.repeatMode) {
                    RepeatMode.OFF -> "Repetir: Desactivado"
                    RepeatMode.ALL -> "Repetir: Todo"
                    RepeatMode.ONE -> "Repetir: Una"
                }
                val repeatActive = state.repeatMode != RepeatMode.OFF
                PlayerPopoverRow(
                    icon = if (state.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    label = repeatLabel,
                    tint = if (repeatActive) (if (isMaterialYou) coverPalette!!.primaryAccent else YtRed) else Color.White,
                    glass = glass,
                    isMaterialYou = isMaterialYou,
                    accent = if (repeatActive) (if (isMaterialYou) coverPalette!!.primaryAccent else YtRed) else Color.White,
                    onClick = { onCycleRepeat(); showModeMenu = false }
                )
            }
        }

        if (showAudioOutputDialog) {
            AdaptiveInTreeDialog(
                onDismissRequest = { showAudioOutputDialog = false },
                title = "Salida de audio",
                subtitle = activeOutputDevice?.name ?: "Predeterminado del sistema",
                hazeState = activeHaze,
                dismissButton = {
                    TextButton(onClick = { showAudioOutputDialog = false }) {
                        Text("Cerrar", color = YtTextSecondary)
                    }
                }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val autoSelected = selectedOutputDeviceId == null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (autoSelected) YtRed.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
                            .clickable {
                                onSelectAudioOutput(null)
                                showAudioOutputDialog = false
                                onToast("Salida de audio: Automático (sistema)")
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = if (autoSelected) controlAccent else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Automático (sistema)",
                                color = if (autoSelected) controlAccent else YtTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Sigue el dispositivo activo del teléfono",
                                color = YtTextSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        if (autoSelected) {
                            Icon(Icons.Filled.CheckCircle, null, tint = controlAccent, modifier = Modifier.size(18.dp))
                        }
                    }

                    audioOutputDevices.forEach { dev ->
                        val isSelected = selectedOutputDeviceId == dev.id
                        val devIcon = when (dev.kind) {
                            AudioOutputKind.BLUETOOTH_HEADSET -> Icons.Filled.BluetoothAudio
                            AudioOutputKind.BLUETOOTH_SPEAKER -> Icons.Filled.Speaker
                            AudioOutputKind.WIRED_HEADSET -> Icons.Filled.Headphones
                            AudioOutputKind.USB_AUDIO -> Icons.Filled.Usb
                            else -> Icons.AutoMirrored.Filled.VolumeUp
                        }
                        val kindLabel = when (dev.kind) {
                            AudioOutputKind.BLUETOOTH_HEADSET -> "Audífonos Bluetooth"
                            AudioOutputKind.BLUETOOTH_SPEAKER -> "Parlante Bluetooth"
                            AudioOutputKind.WIRED_HEADSET -> "Audífonos con cable"
                            AudioOutputKind.USB_AUDIO -> "Dispositivo USB"
                            AudioOutputKind.SPEAKER -> "Altavoz integrado"
                            AudioOutputKind.OTHER -> "Salida externa"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) YtRed.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
                                .clickable {
                                    onSelectAudioOutput(dev.id)
                                    showAudioOutputDialog = false
                                    onToast("Salida: ${dev.name}")
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                devIcon,
                                contentDescription = null,
                                tint = if (isSelected) controlAccent else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    dev.name,
                                    color = if (isSelected) controlAccent else YtTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(kindLabel, color = YtTextSecondary, fontSize = 11.5.sp)
                            }
                            if (isSelected) {
                                Icon(Icons.Filled.CheckCircle, null, tint = controlAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
                    OutlinedButton(
                        onClick = {
                            showAudioOutputDialog = false
                            val ok = AudioOutputManager.openSystemMediaOutputSwitcher(context)
                            if (!ok) {
                                onToast("No se pudo abrir el panel de audio del sistema")
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Settings, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Panel de audio / Bluetooth", color = Color.White, fontSize = 12.5.sp)
                    }
                }
            }
        }

        if (showProviderDialog) {
            LyricsProviderStatusDialog(
                candidates = providerCandidates,
                pendingProviderIds = pendingProviderIds,
                probing = probingProviders,
                activeOverrideProvider = lyricsOverrideProvider,
                hazeState = activeHaze,
                onDismiss = { showProviderDialog = false },
                onSelectAuto = {
                    scope.launch(Dispatchers.IO) { engine.clearManualLyrics(track.videoId) }
                    lyricsOverrideProvider = null
                    showProviderDialog = false
                },
                onSelectCandidate = { cand ->
                    val res = cand.result
                    if (res != null) {
                        lyricsOverrideProvider = cand.providerId
                        lyricsResult = res
                        lyricsLoadedVideoId = track.videoId
                        lyricsError = null
                        lyricsLoading = false
                    } else {
                        lyricsOverrideProvider = cand.providerId
                    }
                    showProviderDialog = false
                },
                onOpenManualSearch = {
                    showProviderDialog = false
                    showManualLyricsDialog = true
                }
            )
        }

        // --- Manual Lyrics Search & Full Preview Dialog ---
        if (showManualLyricsDialog) {
            ManualLyricsSearchDialog(
                engine = engine,
                track = track,
                settings = settings,
                initialCandidates = providerCandidates,
                hazeState = activeHaze,
                onDismiss = { showManualLyricsDialog = false },
                onSelectLyrics = { cand ->
                    val res = cand.result ?: return@ManualLyricsSearchDialog
                    scope.launch(Dispatchers.IO) { engine.setManualLyrics(track.videoId, res) }
                    lyricsResult = res
                    lyricsLoadedVideoId = track.videoId
                    lyricsOverrideProvider = null
                    lyricsError = null
                    lyricsLoading = false
                    showManualLyricsDialog = false
                    onToast("Letra de ${cand.providerName} aplicada")
                }
            )
        }

        // --- Flicker-free Liquid Glass Queue Sheet with drag-reorder, swipe actions & long-press menu ---
        var contextTrack by remember { mutableStateOf<Pair<Int, Track>?>(null) }
        var detailsTrack by remember { mutableStateOf<Pair<Int, Track>?>(null) }

        LiquidGlassOverlaySheet(
            visible = showQueueSheet,
            artworkUrl = track.thumbnailUrl,
            settings = settings,
            fallbackColor = if (isMaterialYou) lerp(YtSurface, coverPalette!!.surfaceTint, 0.45f) else YtSurface,
            horizontalPadding = 12.dp,
            onDismiss = { showQueueSheet = false },
            header = {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                    Text(
                        text = "A continuación (${state.queue.size})",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Mantén pulsado para opciones • Arrastra ≡ para ordenar",
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 11.sp
                    )
                }
            }
        ) {
            QueueSheetContent(
                state = state,
                settings = settings,
                onSkipToQueueIndex = { idx ->
                    onSkipToQueueIndex(idx)
                    showQueueSheet = false
                },
                onRemoveFromQueue = onRemoveFromQueue,
                onMoveQueueItem = onMoveQueueItem,
                onMoveQueueItemToPlayNext = onMoveQueueItemToPlayNext,
                onToggleLikeTrack = onToggleLikeTrack,
                onLongPressTrack = { idx, item -> contextTrack = idx to item },
                onToast = onToast,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }

        contextTrack?.let { (ctxIdx, tr) ->
            QueueTrackContextDialog(
                engine = engine,
                track = tr,
                queueIndex = ctxIdx,
                isCurrent = ctxIdx == state.currentIndex,
                hazeState = activeHaze,
                onDismiss = { contextTrack = null },
                onPlayNext = {
                    val moved = onMoveQueueItemToPlayNext(ctxIdx)
                    if (moved) onToast("Se reproducirá a continuación")
                    contextTrack = null
                },
                onToggleLike = {
                    onToggleLikeTrack(tr)
                    contextTrack = null
                },
                onAddToPlaylist = {
                    onAddToPlaylist(tr)
                    contextTrack = null
                },
                onOpenAlbum = { albumId ->
                    contextTrack = null
                    showQueueSheet = false
                    onCollapse()
                    onOpenAlbum(albumId)
                },
                onOpenArtist = { artistId ->
                    contextTrack = null
                    showQueueSheet = false
                    onCollapse()
                    onOpenArtist(artistId)
                },
                onShowDetails = {
                    detailsTrack = ctxIdx to tr
                    contextTrack = null
                },
                onRemove = {
                    onRemoveFromQueue(ctxIdx)
                    contextTrack = null
                }
            )
        }

        detailsTrack?.let { (dIdx, tr) ->
            val clipboard = LocalClipboardManager.current
            val isCurrentTrack = tr.videoId == state.currentTrack?.videoId
            val albumTitle = tr.albumTitle ?: "No disponible"
            val durationStr = tr.durationText
                ?: tr.durationMs?.let { formatTimeMs(it.toLong()) }
                ?: "Desconocida"
            val quality = state.streamQualityLabel

            AdaptiveInTreeDialog(
                onDismissRequest = { detailsTrack = null },
                title = "Detalles de la canción",
                hazeState = activeHaze,
                dismissButton = {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString("https://music.youtube.com/watch?v=${tr.videoId}"))
                            onToast("Enlace copiado")
                        }
                    ) {
                        Text("Copiar enlace", color = if (isMaterialYou) coverPalette!!.primaryAccent else Color(0xFF90CAF9))
                    }
                },
                confirmButton = {
                    TextButton(onClick = { detailsTrack = null }) {
                        Text("Cerrar", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailRow("Título", tr.title)
                    DetailRow("Artistas", tr.artistDisplay)
                    DetailRow("Álbum", albumTitle)
                    DetailRow("Duración", durationStr)
                    DetailRow("Posición en cola", "${dIdx + 1} de ${state.queue.size}")
                    DetailRow("Video ID", tr.videoId)
                    if (isCurrentTrack && !quality.isNullOrBlank()) {
                        DetailRow("Calidad", quality)
                    }
                    if (tr.isExplicit) {
                        DetailRow("Contenido", "Explícito")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheetContent(
    state: PlaybackUiState,
    settings: PlayerSettings,
    onSkipToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onMoveQueueItemToPlayNext: (Int) -> Boolean,
    onToggleLikeTrack: (Track) -> Unit,
    onLongPressTrack: (Int, Track) -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val queueListState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val defaultRowHeightPx = remember(density) { with(density) { 66.dp.toPx() } }
    val glass = settings.liquidGlassEnabled
    val transparency = settings.liquidGlassTransparency
    val coverPalette = LocalCoverPalette.current
    val isMaterialYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null

    var draggingKey by remember { mutableStateOf<Long?>(null) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }

    val latestQueueSize by rememberUpdatedState(state.queue.size)
    val latestLeftAction by rememberUpdatedState(settings.queueSwipeLeftAction)
    val latestRightAction by rememberUpdatedState(settings.queueSwipeRightAction)
    val latestOnRemove by rememberUpdatedState(onRemoveFromQueue)
    val latestOnMove by rememberUpdatedState(onMoveQueueItem)
    val latestOnPlayNext by rememberUpdatedState(onMoveQueueItemToPlayNext)
    val latestOnToggleLike by rememberUpdatedState(onToggleLikeTrack)
    val latestOnToast by rememberUpdatedState(onToast)

    LazyColumn(
        state = queueListState,
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(
            items = state.queue,
            key = { idx, _ -> state.queueItemIds.getOrElse(idx) { idx.toLong() } }
        ) { idx, item ->
            val itemKey = state.queueItemIds.getOrElse(idx) { idx.toLong() }
            val isCurrent = idx == state.currentIndex
            val isDragging = draggingKey == itemKey
            val latestIdx by rememberUpdatedState(idx)
            val latestItem by rememberUpdatedState(item)
            var alreadyRemoved by remember(itemKey) { mutableStateOf(false) }
            var lastActionMs by remember(itemKey) { mutableLongStateOf(0L) }
            var rowWidthPx by remember(itemKey) { mutableIntStateOf(0) }

            val swipeState = rememberSwipeToDismissBoxState(
                confirmValueChange = { value ->
                    val action = when (value) {
                        SwipeToDismissBoxValue.EndToStart -> latestLeftAction
                        SwipeToDismissBoxValue.StartToEnd -> latestRightAction
                        SwipeToDismissBoxValue.Settled -> return@rememberSwipeToDismissBoxState true
                    }
                    when (action) {
                        QueueSwipeAction.REMOVE -> {
                            if (!alreadyRemoved) {
                                alreadyRemoved = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnRemove(latestIdx)
                            }
                            true
                        }
                        QueueSwipeAction.PLAY_NEXT -> {
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastActionMs > 350L) {
                                lastActionMs = now
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val moved = latestOnPlayNext(latestIdx)
                                latestOnToast(if (moved) "Se reproducirá a continuación" else "Ya se está reproduciendo")
                            }
                            false
                        }
                        QueueSwipeAction.TOGGLE_LIKE -> {
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastActionMs > 350L) {
                                lastActionMs = now
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnToggleLike(latestItem)
                            }
                            false
                        }
                        QueueSwipeAction.NONE -> false
                    }
                },
                positionalThreshold = { it * 0.35f }
            )

            val swipeEnabled = draggingKey == null && (
                settings.queueSwipeLeftAction != QueueSwipeAction.NONE ||
                    settings.queueSwipeRightAction != QueueSwipeAction.NONE
                )

            val rowMod = when {
                isDragging && glass -> Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        enabled = true,
                        shape = RoundedCornerShape(18.dp),
                        hazeState = null,
                        transparency = transparency,
                        elevated = true,
                        borderWidth = 1.3.dp
                    )
                isDragging && isMaterialYou -> Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(coverPalette!!.primaryContainer.copy(alpha = 0.92f))
                    .border(1.3.dp, coverPalette.primaryAccent.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
                isDragging -> Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(YtSurfaceVariant)
                    .border(1.2.dp, YtRed.copy(alpha = 0.70f), RoundedCornerShape(16.dp))
                isCurrent && glass -> Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        enabled = true,
                        shape = RoundedCornerShape(16.dp),
                        hazeState = null,
                        transparency = transparency,
                        elevated = true,
                        borderWidth = 0.9.dp
                    )
                isCurrent && isMaterialYou -> Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(coverPalette!!.primaryContainer.copy(alpha = 0.72f))
                    .border(1.dp, coverPalette.primaryAccent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                else -> Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isCurrent) YtRed.copy(alpha = 0.16f) else Color.Transparent)
            }

            val offsetPx by remember(swipeState) {
                derivedStateOf {
                    runCatching { swipeState.requireOffset() }
                        .getOrDefault(0f)
                        .takeIf { it.isFinite() } ?: 0f
                }
            }
            val absOffset = abs(offsetPx)
            val thresholdPx = (rowWidthPx * 0.35f).coerceAtLeast(1f)
            val reachedThreshold = rowWidthPx > 0 && absOffset >= thresholdPx
            var wasOverThreshold by remember(itemKey) { mutableStateOf(false) }
            LaunchedEffect(reachedThreshold) {
                if (reachedThreshold && !wasOverThreshold) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                wasOverThreshold = reachedThreshold
            }
            val fadeInPx = remember(density) { with(density) { 44.dp.toPx() } }
            val gapMarginPx = remember(density) { with(density) { 4.dp.toPx() } }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { rowWidthPx = it.width }
                    .then(if (!isDragging) Modifier.animateItem() else Modifier)
                    .zIndex(if (isDragging) 10f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragging) draggingOffsetY else 0f
                        scaleX = if (isDragging) 1.025f else 1f
                        scaleY = if (isDragging) 1.025f else 1f
                    }
            ) {
                SwipeToDismissBox(
                    state = swipeState,
                    enableDismissFromStartToEnd = settings.queueSwipeRightAction != QueueSwipeAction.NONE,
                    enableDismissFromEndToStart = settings.queueSwipeLeftAction != QueueSwipeAction.NONE,
                    gesturesEnabled = swipeEnabled,
                    backgroundContent = {
                        val isLeft = offsetPx < -0.5f
                        val isRight = offsetPx > 0.5f
                        val action = when {
                            isLeft -> settings.queueSwipeLeftAction
                            isRight -> settings.queueSwipeRightAction
                            else -> QueueSwipeAction.NONE
                        }
                        val (semanticColor, icon, label) = when (action) {
                            QueueSwipeAction.REMOVE -> Triple(Color(0xFFFF5252), Icons.Filled.Delete, "Quitar")
                            QueueSwipeAction.PLAY_NEXT -> Triple(
                                if (isMaterialYou) coverPalette!!.primaryAccent else Color(0xFF4FC3F7),
                                Icons.AutoMirrored.Filled.PlaylistPlay,
                                "Siguiente"
                            )
                            QueueSwipeAction.TOGGLE_LIKE -> Triple(
                                if (isMaterialYou) coverPalette!!.primaryAccent else Color(0xFFFF4081),
                                Icons.Filled.Favorite,
                                "Me gusta"
                            )
                            QueueSwipeAction.NONE -> Triple(Color.Transparent, null, "")
                        }
                        val revealAlpha = (absOffset / fadeInPx).coerceIn(0f, 1f)
                        val pillWidthPx = (absOffset - gapMarginPx).coerceAtLeast(0f)
                        val pillWidthDp = with(density) { pillWidthPx.toDp() }
                        val iconScale by animateFloatAsState(
                            targetValue = if (reachedThreshold) 1.12f else (0.78f + 0.18f * revealAlpha),
                            label = "swipeIconScale"
                        )
                        val labelAlpha = ((pillWidthDp.value - 74f) / 28f).coerceIn(0f, 1f)

                        Box(modifier = Modifier.fillMaxSize()) {
                            if (icon != null && pillWidthPx > 0.5f) {
                                val align = if (isLeft) Alignment.CenterEnd else Alignment.CenterStart
                                val pillShape = if (isMaterialYou) CircleShape else RoundedCornerShape(if (glass) 18.dp else 14.dp)
                                val isRemove = action == QueueSwipeAction.REMOVE
                                val m3Container = when {
                                    reachedThreshold && isRemove -> Color(0xFFFF6B6B)
                                    reachedThreshold -> coverPalette!!.primaryAccent
                                    isRemove -> Color(0xFF4A2024).copy(alpha = 0.85f * revealAlpha)
                                    else -> coverPalette!!.primaryContainer.copy(alpha = 0.88f * revealAlpha)
                                }
                                val contentTint = when {
                                    isMaterialYou && reachedThreshold && !isRemove -> coverPalette!!.onPrimary
                                    isMaterialYou && reachedThreshold && isRemove -> Color(0xFF230A0A)
                                    isMaterialYou -> if (isRemove) Color(0xFFFF8A80) else coverPalette!!.primaryAccent
                                    glass -> if (reachedThreshold) Color.White else semanticColor.copy(alpha = 0.96f)
                                    else -> if (reachedThreshold) Color.White else semanticColor
                                }
                                val pillMod = when {
                                    glass -> Modifier
                                        .align(align)
                                        .width(pillWidthDp)
                                        .fillMaxHeight()
                                        .liquidGlass(
                                            enabled = true,
                                            shape = pillShape,
                                            hazeState = null,
                                            transparency = transparency,
                                            elevated = reachedThreshold,
                                            borderWidth = if (reachedThreshold) 1.25.dp else 0.85.dp
                                        )
                                        .background(
                                            semanticColor.copy(alpha = revealAlpha * (if (reachedThreshold) 0.36f else 0.16f)),
                                            pillShape
                                        )
                                        .border(
                                            width = if (reachedThreshold) 1.25.dp else 0.85.dp,
                                            color = semanticColor.copy(alpha = revealAlpha * (if (reachedThreshold) 0.82f else 0.38f)),
                                            shape = pillShape
                                        )
                                    isMaterialYou -> Modifier
                                        .align(align)
                                        .width(pillWidthDp)
                                        .fillMaxHeight()
                                        .clip(pillShape)
                                        .background(m3Container)
                                        .border(
                                            width = if (reachedThreshold) 1.2.dp else 0.9.dp,
                                            color = (if (isRemove) Color(0xFFFF6B6B) else coverPalette!!.primaryAccent)
                                                .copy(alpha = revealAlpha * (if (reachedThreshold) 0.72f else 0.32f)),
                                            shape = pillShape
                                        )
                                    else -> Modifier
                                        .align(align)
                                        .width(pillWidthDp)
                                        .fillMaxHeight()
                                        .clip(pillShape)
                                        .background(
                                            if (reachedThreshold) semanticColor.copy(alpha = 0.28f)
                                            else YtSurfaceVariant.copy(alpha = 0.92f * revealAlpha)
                                        )
                                        .border(
                                            width = if (reachedThreshold) 1.2.dp else 0.9.dp,
                                            color = semanticColor.copy(alpha = revealAlpha * (if (reachedThreshold) 0.85f else 0.42f)),
                                            shape = pillShape
                                        )
                                }
                                val bubbleBg = if (glass) semanticColor.copy(alpha = if (reachedThreshold) 0.42f else 0.20f) else Color.Transparent
                                Box(
                                    modifier = pillMod,
                                    contentAlignment = align
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        val iconNode: @Composable () -> Unit = {
                                            Box(
                                                modifier = Modifier
                                                    .size(if (glass) 30.dp else 24.dp)
                                                    .clip(CircleShape)
                                                    .background(bubbleBg)
                                                    .graphicsLayer {
                                                        scaleX = iconScale
                                                        scaleY = iconScale
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    icon,
                                                    contentDescription = label,
                                                    tint = contentTint.copy(alpha = revealAlpha),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        val textNode: @Composable () -> Unit = {
                                            if (labelAlpha > 0.02f) {
                                                Text(
                                                    label,
                                                    color = contentTint.copy(alpha = labelAlpha),
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Clip
                                                )
                                            }
                                        }
                                        if (isRight) {
                                            iconNode()
                                            textNode()
                                        } else {
                                            textNode()
                                            iconNode()
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Row(
                        modifier = rowMod
                            .combinedClickable(
                                onClick = { onSkipToQueueIndex(latestIdx) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPressTrack(latestIdx, latestItem)
                                }
                            )
                            .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(YtSurfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!item.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.thumbnailUrl,
                                    contentDescription = item.title,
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
                                text = item.title,
                                color = if (isCurrent) {
                                    if (isMaterialYou) coverPalette!!.primaryAccent else YtRed
                                } else Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.artistDisplay,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .pointerInput(itemKey) {
                                    var localIdx = 0
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            localIdx = latestIdx
                                            draggingKey = itemKey
                                            draggingOffsetY = 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            draggingOffsetY += dragAmount
                                            val itemHeight = queueListState.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.key == itemKey }
                                                ?.size
                                                ?.toFloat()
                                                ?: defaultRowHeightPx
                                            while (draggingOffsetY > itemHeight * 0.55f && localIdx < latestQueueSize - 1) {
                                                latestOnMove(localIdx, localIdx + 1)
                                                localIdx += 1
                                                draggingOffsetY -= itemHeight
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            while (draggingOffsetY < -itemHeight * 0.55f && localIdx > 0) {
                                                latestOnMove(localIdx, localIdx - 1)
                                                localIdx -= 1
                                                draggingOffsetY += itemHeight
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        },
                                        onDragEnd = {
                                            draggingKey = null
                                            draggingOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggingKey = null
                                            draggingOffsetY = 0f
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DragHandle,
                                contentDescription = "Reordenar",
                                tint = if (isDragging) Color.White else Color.White.copy(alpha = 0.68f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueTrackContextDialog(
    engine: YtMusicEngine,
    track: Track,
    queueIndex: Int,
    isCurrent: Boolean,
    hazeState: HazeState? = null,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onShowDetails: () -> Unit,
    onRemove: () -> Unit
) {
    var isLiked by remember(track.videoId) { mutableStateOf(false) }
    LaunchedEffect(track.videoId) {
        isLiked = withContext(Dispatchers.IO) {
            runCatching { engine.isLiked(track.videoId) }.getOrDefault(false)
        }
    }

    val albumId = track.albumBrowseId
    val albumTitle = track.albumTitle
    val linkedArtists = remember(track.videoId) {
        track.artists.filter { !it.browseId.isNullOrBlank() }
    }

    AdaptiveInTreeDialog(
        onDismissRequest = onDismiss,
        hazeState = hazeState,
        leadingHeader = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val qCover = offlineAwareCoverModel(track.videoId, track.thumbnailUrl)
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(YtSurfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (qCover != null && qCover.toString().isNotBlank()) {
                        AsyncImage(
                            model = qCover,
                            contentDescription = track.title,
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
                        text = track.title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artistDisplay,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(4.dp))

            if (!isCurrent) {
                ContextMenuRow(
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    label = "Reproducir a continuación",
                    onClick = onPlayNext
                )
            }
            ContextMenuRow(
                icon = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                iconTint = if (isLiked) YtRed else Color.White,
                label = if (isLiked) "Quitar de Me gusta" else "Me gusta",
                onClick = onToggleLike
            )
            ContextMenuRow(
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                label = "Añadir a playlist",
                onClick = onAddToPlaylist
            )
            if (!albumId.isNullOrBlank()) {
                ContextMenuRow(
                    icon = Icons.Filled.Album,
                    label = "Ver álbum",
                    subtitle = albumTitle,
                    onClick = { onOpenAlbum(albumId) }
                )
            }
            if (linkedArtists.size == 1) {
                val art = linkedArtists[0]
                val artId = art.browseId
                if (!artId.isNullOrBlank()) {
                    ContextMenuRow(
                        icon = Icons.Filled.Person,
                        label = "Ver artista",
                        subtitle = art.name,
                        onClick = { onOpenArtist(artId) }
                    )
                }
            } else if (linkedArtists.size > 1) {
                linkedArtists.forEach { art ->
                    val artId = art.browseId
                    if (!artId.isNullOrBlank()) {
                        ContextMenuRow(
                            icon = Icons.Filled.Person,
                            label = "Ver artista • ${art.name}",
                            onClick = { onOpenArtist(artId) }
                        )
                    }
                }
            }
            ContextMenuRow(
                icon = Icons.Filled.Info,
                label = "Ver detalles",
                onClick = onShowDetails
            )
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = YtDivider)
            Spacer(Modifier.height(4.dp))
            ContextMenuRow(
                icon = Icons.Filled.Delete,
                iconTint = Color(0xFFFF6B6B),
                label = "Quitar de la cola",
                labelColor = Color(0xFFFF6B6B),
                onClick = onRemove
            )
        }
    }
}

@Composable
private fun AdaptivePlayerPopoverOverlay(
    settings: PlayerSettings,
    hazeState: HazeState?,
    alignment: Alignment,
    paddingBottom: androidx.compose.ui.unit.Dp,
    paddingHorizontal: androidx.compose.ui.unit.Dp,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val coverPalette = LocalCoverPalette.current
    val glass = settings.liquidGlassEnabled
    val isMatYou = settings.visualStyle == VisualStyle.MATERIAL_YOU && coverPalette != null
    val menuShape = RoundedCornerShape(if (isMatYou) 28.dp else 22.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (glass) 0.18f else 0.34f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss
            )
    ) {
        val cardMod = when {
            glass -> Modifier
                .align(alignment)
                .padding(horizontal = paddingHorizontal)
                .padding(bottom = paddingBottom)
                .width(248.dp)
                .liquidGlass(
                    enabled = true,
                    shape = menuShape,
                    hazeState = hazeState,
                    blurDp = settings.liquidGlassBlurDp,
                    transparency = settings.liquidGlassTransparency,
                    elevated = true,
                    borderWidth = 1.15.dp,
                    fallbackColor = Color(0xE2161924)
                )
            isMatYou -> Modifier
                .align(alignment)
                .padding(horizontal = paddingHorizontal)
                .padding(bottom = paddingBottom)
                .width(248.dp)
                .clip(menuShape)
                .background(lerp(YtSurface, coverPalette!!.primaryContainer, 0.88f))
                .border(1.2.dp, coverPalette.primaryAccent.copy(alpha = 0.36f), menuShape)
            else -> Modifier
                .align(alignment)
                .padding(horizontal = paddingHorizontal)
                .padding(bottom = paddingBottom)
                .width(248.dp)
                .clip(menuShape)
                .background(YtSurface)
                .border(0.9.dp, YtDivider, menuShape)
        }
        Column(
            modifier = cardMod
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                )
                .padding(vertical = 8.dp, horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content
        )
    }
}

@Composable
private fun PlayerPopoverRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    glass: Boolean,
    isMaterialYou: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (isMaterialYou) 20.dp else 14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(if (isMaterialYou) CircleShape else RoundedCornerShape(9.dp))
                .background(
                    when {
                        isMaterialYou -> accent.copy(alpha = 0.18f)
                        glass -> Color.White.copy(alpha = 0.12f)
                        else -> YtSurfaceVariant
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (isMaterialYou) accent else tint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ContextMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    subtitle: String? = null,
    iconTint: Color = Color.White,
    labelColor: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = labelColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.56f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun BoxScope.LiquidGlassOverlaySheet(
    visible: Boolean,
    artworkUrl: String?,
    settings: PlayerSettings,
    fallbackColor: Color,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onDismiss: () -> Unit,
    header: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            dragOffsetY.snapTo(0f)
        }
    }

    val nestedScrollConnection = remember(dismissThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (dragOffsetY.value > 0f && available.y < 0f) {
                    val newOffset = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    val consumedY = newOffset - dragOffsetY.value
                    scope.launch { dragOffsetY.snapTo(newOffset) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    val newOffset = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    scope.launch { dragOffsetY.snapTo(newOffset) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) {
                    if (dragOffsetY.value > dismissThresholdPx || available.y > 900f) {
                        onDismiss()
                    } else {
                        dragOffsetY.animateTo(
                            0f,
                            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                        )
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    // Separate pure fade scrim (never shares alpha layer with glass surface)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(onClick = onDismiss)
        )
    }

    // Pure slideInVertically/slideOutVertically + cached blurred texture = zero Liquid Glass flicker
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it },
        exit = slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it },
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        val sheetShape = if (settings.visualStyle == VisualStyle.MATERIAL_YOU) {
            RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)
        } else {
            RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        }
        val glass = settings.liquidGlassEnabled
        val transparency = settings.liquidGlassTransparency
        val sheetBlurPct = ((settings.backdropBlurPercent * 0.55f) + (settings.liquidGlassBlurDp * 2.2f))
            .coerceIn(0f, 100f)
        val backdropAlpha = (1f - transparency * 0.32f).coerceIn(0.45f, 0.90f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                .nestedScroll(nestedScrollConnection)
                .clip(sheetShape)
        ) {
            if (glass) {
                BlurredAlbumBackdrop(
                    artworkUrl = artworkUrl,
                    backdropBlurPercent = sheetBlurPct,
                    transparency = transparency,
                    liquidGlassEnabled = true,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(backdropAlpha)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlass(
                        enabled = glass,
                        shape = sheetShape,
                        hazeState = null,
                        transparency = transparency,
                        elevated = true,
                        borderWidth = 1.15.dp,
                        fallbackColor = fallbackColor
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = horizontalPadding)
                    .padding(top = 8.dp, bottom = 18.dp)
            ) {
                // Entire drag handle + header zone supports direct swipe-down to dismiss
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(dismissThresholdPx) {
                            detectVerticalDragGestures(
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                    scope.launch { dragOffsetY.snapTo(next) }
                                },
                                onDragEnd = {
                                    if (dragOffsetY.value > dismissThresholdPx) {
                                        onDismiss()
                                    } else {
                                        scope.launch {
                                            dragOffsetY.animateTo(
                                                0f,
                                                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        dragOffsetY.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                                        )
                                    }
                                }
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(4.5.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.50f))
                        )
                    }
                    header()
                }
                content()
            }
        }
    }
}

private fun buildInitialProviderCandidates(settings: PlayerSettings): List<LyricsProviderCandidate> {
    val metaById = ALL_LYRICS_PROVIDERS.associateBy { it.id }
    val orderedIds = (settings.providerOrder + ALL_LYRICS_PROVIDERS.map { it.id }).distinct()
    val hasBl = settings.betterLyricsApiUrl.isNotBlank() || settings.betterLyricsApiKey.isNotBlank()
    val hasSm = settings.simpMusicApiUrl.isNotBlank()
    val hasPx = settings.paxsenixApiKey.isNotBlank()

    return orderedIds.mapNotNull { id ->
        val meta = metaById[id] ?: return@mapNotNull null
        val missingCfg = when (id) {
            "betterlyrics_api" -> !hasBl
            "simpmusic" -> !hasSm
            "paxsenix_ext" -> !hasPx
            else -> false
        }
        LyricsProviderCandidate(
            providerId = id,
            providerName = meta.displayName,
            found = false,
            requiresConfig = missingCfg,
            errorReason = if (missingCfg) "Requiere configurar API/URL" else null,
            result = null
        )
    }
}

@Composable
private fun SyncedLyricLineRow(
    line: LyricLine,
    isSynced: Boolean,
    isActive: Boolean,
    isPast: Boolean,
    useWordSync: Boolean,
    allowGlow: Boolean = true,
    posMsProvider: () -> Long,
    activeFontSizeSp: Float,
    lineHeightSp: Float,
    inactiveScale: Float,
    glass: Boolean,
    transparency: Float,
    isMaterialYou: Boolean,
    m3HighlightColor: Color,
    onSeek: (() -> Unit)?
) {
    val lineScale by animateFloatAsState(
        targetValue = if (!isSynced || isActive) 1f else inactiveScale,
        animationSpec = spring(
            dampingRatio = 0.84f,
            stiffness = Spring.StiffnessLow
        ),
        label = "lyricLineScale"
    )
    val highlightAlpha by animateFloatAsState(
        targetValue = if (isSynced && isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "lyricHighlightAlpha"
    )
    val textAlpha by animateFloatAsState(
        targetValue = when {
            !isSynced -> 0.90f
            isActive -> 1f
            isPast -> 0.50f
            else -> 0.35f
        },
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "lyricTextAlpha"
    )

    val rowShape = RoundedCornerShape(if (isMaterialYou) 22.dp else 16.dp)
    val bgColor = when {
        highlightAlpha <= 0.01f -> Color.Transparent
        isMaterialYou -> m3HighlightColor.copy(alpha = 0.52f * highlightAlpha)
        glass -> Color.White.copy(alpha = ((0.16f - 0.06f * transparency).coerceIn(0.08f, 0.16f)) * highlightAlpha)
        else -> Color.White.copy(alpha = 0.10f * highlightAlpha)
    }
    val borderMod = if (glass && highlightAlpha > 0.01f) {
        Modifier.border(0.85.dp, Color.White.copy(alpha = 0.24f * highlightAlpha), rowShape)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(bgColor, rowShape)
            .then(borderMod)
            .then(if (onSeek != null) Modifier.clickable(onClick = onSeek) else Modifier)
            .padding(horizontal = 13.dp, vertical = 7.dp)
            .graphicsLayer {
                scaleX = lineScale
                scaleY = lineScale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
    ) {
        if (isActive && useWordSync && line.words.isNotEmpty()) {
            KaraokeLineText(
                line = line,
                posMsProvider = posMsProvider,
                fontSizeSp = activeFontSizeSp,
                lineHeightSp = lineHeightSp,
                allowGlow = allowGlow,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                text = line.text.ifEmpty { " " },
                color = Color.White.copy(alpha = textAlpha),
                fontSize = activeFontSizeSp.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = lineHeightSp.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun KaraokeLineText(
    line: LyricLine,
    posMsProvider: () -> Long,
    fontSizeSp: Float,
    lineHeightSp: Float,
    allowGlow: Boolean = true,
    modifier: Modifier = Modifier
) {
    val posMs = posMsProvider() + 30L
    val dimAlpha = 0.36f
    val annotated = buildAnnotatedString {
        line.words.forEachIndexed { idx, word ->
            val rawText = word.text
            if (rawText.isNotEmpty()) {
                val wStart = word.startMs.toLong()
                val effEnd = maxOf(word.endMs.toLong(), wStart + 165L)
                val dur = (effEnd - wStart).coerceAtLeast(1L)

                when {
                    posMs <= wStart -> {
                        withStyle(
                            SpanStyle(
                                color = Color.White.copy(alpha = dimAlpha),
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append(rawText)
                        }
                    }
                    posMs >= effEnd + 180L -> {
                        withStyle(
                            SpanStyle(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append(rawText)
                        }
                    }
                    posMs >= effEnd -> {
                        val afterGlow = (1f - ((posMs - effEnd).toFloat() / 180f)).coerceIn(0f, 1f)
                        withStyle(
                            SpanStyle(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                shadow = if (allowGlow && afterGlow > 0.04f) {
                                    Shadow(
                                        color = Color.White.copy(alpha = 0.38f * afterGlow),
                                        offset = Offset.Zero,
                                        blurRadius = 13f * afterGlow
                                    )
                                } else null
                            )
                        ) {
                            append(rawText)
                        }
                    }
                    else -> {
                        // Progressive smoothstep sweep across characters with soft vocal glow
                        val prog = ((posMs - wStart).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        val visibleLen = rawText.trimEnd(' ').length.coerceAtLeast(1)
                        val feather = (1.6f / visibleLen.toFloat()).coerceIn(0.32f, 0.85f)
                        val glowPeak = (4f * prog * (1f - prog)).coerceIn(0.25f, 1f)
                        val activeShadow = if (allowGlow) {
                            Shadow(
                                color = Color.White.copy(alpha = 0.42f * glowPeak),
                                offset = Offset.Zero,
                                blurRadius = 14f
                            )
                        } else null
                        rawText.forEachIndexed { cIdx, ch ->
                            if (ch == ' ') {
                                append(' ')
                            } else {
                                val charPos = (cIdx + 0.5f) / visibleLen.toFloat()
                                val rawT = ((prog * (1f + feather) - charPos + feather * 0.5f) / feather)
                                    .coerceIn(0f, 1f)
                                val smoothT = rawT * rawT * (3f - 2f * rawT)
                                val charAlpha = dimAlpha + (1f - dimAlpha) * smoothT
                                withStyle(
                                    SpanStyle(
                                        color = Color.White.copy(alpha = charAlpha),
                                        fontWeight = FontWeight.Bold,
                                        shadow = if (smoothT > 0.08f) activeShadow else null
                                    )
                                ) {
                                    append(ch)
                                }
                            }
                        }
                    }
                }
            }
            if (!word.isPart && !rawText.endsWith(' ') && idx + 1 < line.words.size) {
                append(" ")
            }
        }
    }
    Text(
        text = annotated,
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        modifier = modifier
    )
}

@Composable
private fun LyricsProviderStatusDialog(
    candidates: List<LyricsProviderCandidate>,
    pendingProviderIds: Set<String>,
    probing: Boolean,
    activeOverrideProvider: String?,
    hazeState: HazeState? = null,
    onDismiss: () -> Unit,
    onSelectAuto: () -> Unit,
    onSelectCandidate: (LyricsProviderCandidate) -> Unit,
    onOpenManualSearch: () -> Unit
) {
    AdaptiveInTreeDialog(
        onDismissRequest = onDismiss,
        hazeState = hazeState,
        leadingHeader = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Proveedores de letras",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (probing) {
                    CircularProgressIndicator(
                        color = YtRed,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                item(key = "auto") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onSelectAuto)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Automático (por prioridad)",
                                color = if (activeOverrideProvider == null) YtRed else Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Elige la mejor fuente sincronizada disponible",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 11.sp
                            )
                        }
                        if (activeOverrideProvider == null) {
                            Icon(Icons.Filled.CheckCircle, null, tint = YtRed, modifier = Modifier.size(18.dp))
                        }
                    }
                    HorizontalDivider(color = YtDivider)
                }

                itemsIndexed(candidates, key = { _, c -> c.providerId }) { _, cand ->
                    val res = cand.result
                    val isRowProbing = cand.providerId in pendingProviderIds && !cand.found && !cand.requiresConfig
                    val selected = activeOverrideProvider == cand.providerId
                    val statusColor = when {
                        res?.isWordSynced == true -> Color(0xFFFFD54F)
                        res?.isSynced == true -> Color(0xFF69F0AE)
                        cand.found -> Color(0xFF90CAF9)
                        isRowProbing -> Color.White.copy(alpha = 0.62f)
                        cand.requiresConfig -> Color.White.copy(alpha = 0.42f)
                        else -> Color(0xFFFF8A80).copy(alpha = 0.78f)
                    }
                    val statusText = when {
                        res?.isWordSynced == true -> "✓ Karaoke · ${res.lines.size} líneas"
                        res?.isSynced == true -> "✓ Sync · ${res.lines.size} líneas"
                        res != null -> "✓ Texto · ${res.lines.size} líneas"
                        isRowProbing -> "Verificando…"
                        cand.requiresConfig -> "⚙ Requiere API/URL"
                        else -> "✕ Sin resultado"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = cand.found || isRowProbing) { onSelectCandidate(cand) }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cand.providerName,
                                color = when {
                                    selected -> YtRed
                                    cand.found || isRowProbing -> Color.White
                                    else -> Color.White.copy(alpha = 0.48f)
                                },
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = statusText,
                                color = statusColor,
                                fontSize = 11.5.sp
                            )
                        }
                        if (isRowProbing && !selected) {
                            CircularProgressIndicator(
                                color = Color.White.copy(alpha = 0.45f),
                                strokeWidth = 1.6.dp,
                                modifier = Modifier.size(13.dp)
                            )
                        } else if (selected) {
                            Icon(Icons.Filled.CheckCircle, null, tint = YtRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            HorizontalDivider(color = YtDivider)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onOpenManualSearch,
                colors = ButtonDefaults.buttonColors(containerColor = YtRed),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Icon(Icons.Filled.Search, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Buscar letra manualmente", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ManualLyricsSearchDialog(
    engine: YtMusicEngine,
    track: Track,
    settings: PlayerSettings,
    initialCandidates: List<LyricsProviderCandidate>,
    hazeState: HazeState? = null,
    onDismiss: () -> Unit,
    onSelectLyrics: (LyricsProviderCandidate) -> Unit
) {
    val scope = rememberCoroutineScope()
    var titleQuery by remember { mutableStateOf(track.title) }
    var artistQuery by remember { mutableStateOf(track.artistDisplay) }
    var results by remember { mutableStateOf(initialCandidates) }
    var searching by remember { mutableStateOf(false) }
    var previewCandidate by remember { mutableStateOf<LyricsProviderCandidate?>(null) }

    fun runSearch() {
        val t = titleQuery.trim()
        val a = artistQuery.trim()
        if (t.isEmpty()) return
        searching = true
        val initial = buildInitialProviderCandidates(settings)
        results = initial
        val toProbe = initial.filterNot { it.requiresConfig }.map { it.providerId }
        scope.launch {
            val fullOpts = settings.toLyricsQueryOptions(overrideProvider = null)
            kotlinx.coroutines.coroutineScope {
                for (pid in toProbe) {
                    launch(Dispatchers.IO) {
                        val cand = runCatching {
                            engine.probeLyricsProvider("", t, a, track.durationMs, pid, fullOpts)
                        }.getOrNull()
                        if (cand != null) {
                            withContext(Dispatchers.Main.immediate) {
                                results = results.map { existing ->
                                    if (existing.providerId == pid) cand else existing
                                }
                            }
                        }
                    }
                }
            }
            searching = false
        }
    }

    AdaptiveInTreeDialog(
        onDismissRequest = onDismiss,
        hazeState = hazeState
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val preview = previewCandidate
            if (preview != null && preview.result != null) {
                val res = preview.result!!
                val badge = when {
                    res.isWordSynced -> "Karaoke"
                    res.isSynced -> "Sincronizada"
                    else -> "Texto plano"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preview.providerName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$badge · ${res.lines.size} líneas", color = Color(0xFFFFD54F), fontSize = 12.sp)
                    }
                    IconButton(onClick = { previewCandidate = null }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Cerrar vista previa", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = YtDivider)
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 380.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.25f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(res.lines) { _, line ->
                        val ts = line.timeMs?.let { "[${formatTimeMs(it.toLong())}] " } ?: ""
                        Text(
                            text = if (line.text.isBlank()) " " else "$ts${line.text}",
                            color = Color.White.copy(alpha = if (line.text.isBlank()) 0.3f else 0.90f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { previewCandidate = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Volver", color = Color.White, fontSize = 13.sp)
                    }
                    Button(
                        onClick = { onSelectLyrics(preview) },
                        colors = ButtonDefaults.buttonColors(containerColor = YtRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Usar esta letra", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Buscar letra manualmente",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(8.dp))
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = YtRed,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = Color.White,
                    unfocusedLabelColor = Color.White.copy(alpha = 0.65f)
                )
                OutlinedTextField(
                    value = titleQuery,
                    onValueChange = { titleQuery = it },
                    label = { Text("Título de la canción") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = artistQuery,
                    onValueChange = { artistQuery = it },
                    label = { Text("Artista") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { runSearch() },
                    enabled = !searching && titleQuery.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (searching) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Buscando en proveedores…", color = Color.White, fontSize = 13.sp)
                    } else {
                        Icon(Icons.Filled.Search, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Buscar en todos", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = YtDivider)
                Spacer(Modifier.height(6.dp))

                val foundList = results.filter { it.found && it.result != null }
                val missingList = results.filterNot { it.found && it.result != null }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (foundList.isEmpty() && !searching) {
                        item(key = "none") {
                            Text(
                                text = "Pulsa «Buscar en todos» o ajusta el título/artista.",
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                    itemsIndexed(foundList, key = { _, c -> "f_${c.providerId}" }) { _, cand ->
                        val res = cand.result!!
                        val snippet = res.lines.take(2).joinToString(" / ") { it.text.trim() }.take(70)
                        val typeLabel = when {
                            res.isWordSynced -> "Karaoke"
                            res.isSynced -> "Sync"
                            else -> "Texto"
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable { previewCandidate = cand }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(cand.providerName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(
                                    "$typeLabel · ${res.lines.size}",
                                    color = if (res.isWordSynced) Color(0xFFFFD54F) else Color(0xFF69F0AE),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (snippet.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(snippet, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("Toca para previsualizar completa", color = Color(0xFF90CAF9), fontSize = 10.5.sp)
                        }
                    }
                    if (missingList.isNotEmpty()) {
                        item(key = "missing_hdr") {
                            Text(
                                text = "Sin resultados (${missingList.size})",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        itemsIndexed(missingList, key = { _, c -> "m_${c.providerId}" }) { _, cand ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(cand.providerName, color = Color.White.copy(alpha = 0.42f), fontSize = 11.5.sp)
                                Text(
                                    if (cand.requiresConfig) "Requiere API" else "Sin resultado",
                                    color = Color.White.copy(alpha = 0.35f),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
