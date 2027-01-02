package com.ytmusic.rust.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ytmusic.rust.MainActivity
import com.ytmusic.rust.YtMusicApp
import com.ytmusic.rust.data.PlaybackSessionStore
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val retriedVideos = ConcurrentHashMap.newKeySet<String>()

    override fun onCreate() {
        super.onCreate()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 30_000,
                /* maxBufferMs = */ 120_000,
                /* bufferForPlaybackMs = */ 750,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000
            )
            .build()

        val errorPolicy = object : DefaultLoadErrorHandlingPolicy(1) {
            override fun getRetryDelayMsFor(
                loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo
            ): Long {
                val is403 = generateSequence<Throwable>(loadErrorInfo.exception) { it.cause }
                    .any { it is HttpDataSource.InvalidResponseCodeException && it.responseCode == 403 }
                if (is403 || loadErrorInfo.errorCount > 1) {
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(loadErrorInfo)
            }
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(
            OfflineAwareDataSource.Factory(AudioCacheManager.cacheDataSourceFactory(this))
        )
            .setLoadErrorHandlingPolicy(errorPolicy)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(GaplessSilenceTrimAudioProcessor()))
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setPauseAtEndOfMediaItems(false)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val item = player.currentMediaItem ?: return
                val videoId = item.mediaId
                if (videoId.isNotBlank() && retriedVideos.add(videoId)) {
                    Log.w(TAG, "Playback error on $videoId, invalidating stream cache and retrying once")
                    YtMusicApp.engine.invalidateStreamCache(videoId)
                    val resumePos = player.currentPosition.coerceAtLeast(0L)
                    player.prepare()
                    if (resumePos > 0L) {
                        player.seekTo(resumePos)
                    }
                    player.play()
                }
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                mediaItem?.mediaId?.let { retriedVideos.remove(it) }
            }
        })

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(ACTION_SET_AUDIO_OUTPUT_DEVICE, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(commands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == ACTION_SET_AUDIO_OUTPUT_DEVICE) {
                    val deviceId = args.getInt(EXTRA_DEVICE_ID, -1)
                    val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    val targetDevice = if (deviceId >= 0 && am != null) {
                        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                            .firstOrNull { it.id == deviceId }
                    } else {
                        null
                    }
                    runCatching {
                        player.setPreferredAudioDevice(targetDevice)
                        AudioOutputManager.setSelectedDeviceId(targetDevice?.id)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setCallback(sessionCallback)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player != null && player.mediaItemCount > 0) {
            PlaybackSessionStore.updatePosition(
                this,
                player.currentMediaItemIndex,
                player.currentPosition.coerceAtLeast(0L)
            )
        }
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            if (player.mediaItemCount > 0) {
                PlaybackSessionStore.updatePosition(
                    this@PlaybackService,
                    player.currentMediaItemIndex,
                    player.currentPosition.coerceAtLeast(0L)
                )
            }
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
        const val SCHEME_YTMUSIC = "ytmusic"
        const val ACTION_SET_AUDIO_OUTPUT_DEVICE = "com.rustmusic.app.SET_AUDIO_OUTPUT_DEVICE"
        const val EXTRA_DEVICE_ID = "device_id"
        private const val TAG = "YtMusicPlayback"

        fun streamUri(videoId: String): Uri = Uri.parse("$SCHEME_YTMUSIC://$videoId")
    }
}
