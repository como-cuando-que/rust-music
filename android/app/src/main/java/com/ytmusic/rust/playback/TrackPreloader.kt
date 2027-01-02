package com.ytmusic.rust.playback

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheWriter
import com.ytmusic.rust.data.AppSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import uniffi.ytmusic_core.RepeatMode
import uniffi.ytmusic_core.Track
import uniffi.ytmusic_core.YtMusicEngine

@OptIn(UnstableApi::class)
object TrackPreloader {
    private const val TAG = "YtMusicPlayback"
    private const val IMMEDIATE_NEXT_PRELOAD_BYTES = 2L * 1024L * 1024L // 2 MB (matches ChunkedYoutubeDataSource)
    private const val NEXT_PRELOAD_BYTES = 1024L * 1024L // 1 MB (~60s of 128 kbps AAC)
    private const val INITIAL_DELAY_MS = 600L
    private const val LYRICS_INITIAL_DELAY_MS = 450L
    private const val MAX_LYRICS_PRELOAD_UPCOMING = 2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    private var lyricsJob: Job? = null
    @Volatile
    private var activeWriter: CacheWriter? = null

    fun preloadUpcoming(
        context: Context,
        engine: YtMusicEngine,
        tracks: List<Track>,
        currentIndex: Int,
        repeatMode: RepeatMode,
        shuffleEnabled: Boolean = false
    ) {
        cancel()
        if (tracks.isEmpty() || currentIndex !in tracks.indices) return

        val currentTrack = tracks[currentIndex]
        val currentId = currentTrack.videoId

        // 1. Background lyrics preload (current + up to 2 upcoming tracks) + warm provider selector cache
        if (AppSettingsStore.current.preloadLyrics) {
            val lyricsTargets = mutableListOf(currentTrack)
            for (offset in 1..MAX_LYRICS_PRELOAD_UPCOMING) {
                val nextIdx = currentIndex + offset
                val resolvedIdx = when {
                    nextIdx < tracks.size -> nextIdx
                    repeatMode == RepeatMode.ALL && tracks.size > 1 -> nextIdx % tracks.size
                    else -> -1
                }
                if (resolvedIdx in tracks.indices) {
                    val cand = tracks[resolvedIdx]
                    if (lyricsTargets.none { it.videoId == cand.videoId }) {
                        lyricsTargets.add(cand)
                    }
                }
            }
            lyricsJob = scope.launch {
                delay(LYRICS_INITIAL_DELAY_MS)
                val opts = AppSettingsStore.current.toLyricsQueryOptions()
                for ((idx, tr) in lyricsTargets.withIndex()) {
                    if (!isActive) break
                    val ok = runCatching {
                        engine.getLyricsWithOptions(
                            tr.videoId,
                            tr.title,
                            tr.artistDisplay,
                            tr.durationMs,
                            opts
                        )
                    }.isSuccess
                    if (ok) {
                        Log.d(TAG, "Preloaded lyrics for ${tr.videoId}")
                    }
                    // Pre-probe all other enabled providers for the active track so the source picker opens warm
                    if (idx == 0 && isActive) {
                        val s = AppSettingsStore.current
                        val toWarm = s.providerOrder.filter { it in s.enabledProviders }
                        coroutineScope {
                            for (pid in toWarm) {
                                launch {
                                    runCatching {
                                        engine.probeLyricsProvider(
                                            tr.videoId,
                                            tr.title,
                                            tr.artistDisplay,
                                            tr.durationMs,
                                            pid,
                                            opts
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Background audio preload for gapless transitions (skip linear preload while shuffle is active)
        if (shuffleEnabled) return
        val preloadCount = AppSettingsStore.current.preloadCount.coerceIn(0, 5)
        val immediateNextIdx = when {
            currentIndex + 1 < tracks.size -> currentIndex + 1
            repeatMode == RepeatMode.ALL && tracks.size > 1 -> 0
            else -> -1
        }

        val appCtx = context.applicationContext
        if (preloadCount == 0) {
            // Even when preloadCount == 0, resolve stream JSON (~4 KB) of immediate next track for gapless start
            val nextTr = tracks.getOrNull(immediateNextIdx)
            if (nextTr != null && nextTr.videoId != currentId && !TrackDownloadManager.isDownloaded(nextTr.videoId)) {
                activeJob = scope.launch {
                    delay(INITIAL_DELAY_MS)
                    runCatching { engine.getStreamInfo(nextTr.videoId) }
                }
            }
            return
        }

        val nextCandidates = mutableListOf<Pair<Int, Track>>()
        for (offset in 1..preloadCount) {
            val nextIdx = currentIndex + offset
            val resolvedIdx = when {
                nextIdx < tracks.size -> nextIdx
                repeatMode == RepeatMode.ALL && tracks.size > 1 -> nextIdx % tracks.size
                else -> -1
            }
            if (resolvedIdx in tracks.indices) {
                val cand = tracks[resolvedIdx]
                if (cand.videoId != currentId &&
                    !TrackDownloadManager.isDownloaded(cand.videoId) &&
                    nextCandidates.none { it.second.videoId == cand.videoId }
                ) {
                    nextCandidates.add(offset to cand)
                }
            }
        }
        if (nextCandidates.isEmpty()) return

        activeJob = scope.launch {
            delay(INITIAL_DELAY_MS)
            // Preload 2 MB for the immediate next track (seamless gapless start), 1 MB for subsequent ones
            for ((offset, track) in nextCandidates) {
                if (!isActive) break
                val bytes = if (offset == 1) IMMEDIATE_NEXT_PRELOAD_BYTES else NEXT_PRELOAD_BYTES
                cacheTrackBytes(
                    appCtx = appCtx,
                    engine = engine,
                    videoId = track.videoId,
                    maxBytes = bytes
                )
            }
        }
    }

    private fun cacheTrackBytes(
        appCtx: Context,
        engine: YtMusicEngine,
        videoId: String,
        maxBytes: Long
    ) {
        try {
            val info = engine.getStreamInfo(videoId)
            val totalLen = info.contentLength?.toLong()
            val targetBytes = if (totalLen != null && totalLen > 0L) {
                minOf(maxBytes, totalLen)
            } else {
                maxBytes
            }
            val already = AudioCacheManager.getCachedBytes(appCtx, videoId)
            if (already >= targetBytes) {
                Log.d(TAG, "Preload skip $videoId ($already/$targetBytes bytes cached)")
                return
            }
            val dataSpec = DataSpec.Builder()
                .setUri(PlaybackService.streamUri(videoId))
                .setKey(videoId)
                .setPosition(0L)
                .setLength(targetBytes)
                .build()

            val writer = CacheWriter(
                AudioCacheManager.createDataSourceForDownloading(appCtx),
                dataSpec,
                null,
                null
            )
            activeWriter = writer
            writer.cache()
            activeWriter = null
            Log.d(TAG, "Preloaded $videoId ($targetBytes bytes)")
        } catch (e: Exception) {
            activeWriter = null
            Log.w(TAG, "Preload failed for $videoId: ${e.message}")
        }
    }

    fun cancel() {
        activeWriter?.cancel()
        activeWriter = null
        activeJob?.cancel()
        activeJob = null
        lyricsJob?.cancel()
        lyricsJob = null
    }
}
