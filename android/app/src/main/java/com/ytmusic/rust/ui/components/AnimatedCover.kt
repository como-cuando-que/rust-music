package com.ytmusic.rust.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.TextureView
import java.io.File
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/**
 * Silent looping HLS animated album cover rendered onto a `TextureView` so Compose clipping,
 * Haze sampling, and Apple Music-style bottom `DstIn` gradient feathering work seamlessly
 * without `SurfaceView` z-order artifacts.
 *
 * Automatically pauses/releases when the player closes or the app enters the background.
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedAlbumCoverLayer(
    mediaSource: String?,
    isActive: Boolean,
    fadeBottomAppleStyle: Boolean,
    maxVideoSizePx: Int = 1080,
    modifier: Modifier = Modifier
) {
    if (mediaSource.isNullOrBlank()) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var firstFrameRendered by remember(mediaSource) { mutableStateOf(false) }
    var videoWidth by remember(mediaSource) { mutableIntStateOf(0) }
    var videoHeight by remember(mediaSource) { mutableIntStateOf(0) }
    var textureRef by remember { mutableStateOf<TextureView?>(null) }

    val exoPlayer = remember(context, maxVideoSizePx) {
        ExoPlayer.Builder(context.applicationContext)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .setMaxVideoSize(maxVideoSizePx, (maxVideoSizePx * 4) / 3)
                    .build()
            }
    }

    fun applyCenterCrop(view: TextureView?, vW: Int, vH: Int) {
        if (view == null || vW <= 0 || vH <= 0) return
        val viewW = view.width.toFloat()
        val viewH = view.height.toFloat()
        if (viewW <= 0f || viewH <= 0f) return

        val videoRatio = vW.toFloat() / vH.toFloat()
        val viewRatio = viewW / viewH
        val scaleX: Float
        val scaleY: Float
        if (videoRatio > viewRatio) {
            scaleX = videoRatio / viewRatio
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewRatio / videoRatio
        }
        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        view.setTransform(matrix)
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoWidth = videoSize.width
                videoHeight = videoSize.height
                applyCenterCrop(textureRef, videoSize.width, videoSize.height)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.clearVideoTextureView(textureRef)
            exoPlayer.release()
        }
    }

    LaunchedEffect(mediaSource) {
        firstFrameRendered = false
        val isLocal = mediaSource.startsWith("/") || mediaSource.startsWith("file://")
        val item = if (isLocal) {
            val uri = if (mediaSource.startsWith("/")) Uri.fromFile(File(mediaSource)) else Uri.parse(mediaSource)
            MediaItem.fromUri(uri)
        } else {
            MediaItem.Builder()
                .setUri(mediaSource)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
        }
        exoPlayer.setMediaItem(item)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = isActive
    }

    LaunchedEffect(isActive) {
        exoPlayer.playWhenReady = isActive
    }

    DisposableEffect(lifecycleOwner, isActive) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    if (isActive) exoPlayer.playWhenReady = true
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    exoPlayer.playWhenReady = false
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val fadeAlpha by animateFloatAsState(
        targetValue = if (firstFrameRendered) 1f else 0f,
        animationSpec = tween(durationMillis = 380),
        label = "animatedCoverFade"
    )

    val layerMod = if (fadeBottomAppleStyle) {
        modifier
            .graphicsLayer {
                alpha = fadeAlpha
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Black,
                        0.82f to Color.Black,
                        0.94f to Color.Black.copy(alpha = 0.55f),
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    } else {
        modifier.graphicsLayer { alpha = fadeAlpha }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                textureRef = this
                exoPlayer.setVideoTextureView(this)
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        exoPlayer.setVideoTextureView(this@apply)
                        applyCenterCrop(this@apply, videoWidth, videoHeight)
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                        applyCenterCrop(this@apply, videoWidth, videoHeight)
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                }
            }
        },
        update = { view ->
            applyCenterCrop(view, videoWidth, videoHeight)
        },
        modifier = layerMod.fillMaxSize()
    )
}
