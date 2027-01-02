package com.ytmusic.rust.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.ytmusic.rust.data.AppScreenCache
import com.ytmusic.rust.data.AppSettingsStore
import com.ytmusic.rust.data.PlaybackSessionStore
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.ytmusic_core.ArtistRef
import uniffi.ytmusic_core.RepeatMode
import uniffi.ytmusic_core.Track
import uniffi.ytmusic_core.YtMusicEngine

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0L,
    val queue: List<Track> = emptyList(),
    val queueItemIds: List<Long> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isCurrentLiked: Boolean = false,
    val streamQualityLabel: String? = null,
    val errorMessage: String? = null
)

class PlaybackController(
    private val context: Context,
    private val engine: YtMusicEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null
    private var watchtimeJob: Job? = null
    private var lastRecordedVideoId: String? = null
    private val queueIdCounter = AtomicLong(1L)
    private var queueEpoch: Long = 0L
    private var isExtendingAutoplay: Boolean = false
    private var lastAutoplaySeedId: String? = null

    private fun newQueueIds(count: Int): List<Long> = List(count) { queueIdCounter.getAndIncrement() }

    private fun reconcileIds(ids: List<Long>, targetSize: Int): List<Long> = when {
        ids.size == targetSize -> ids
        ids.size > targetSize -> ids.take(targetSize)
        else -> ids + newQueueIds(targetSize - ids.size)
    }

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _historyVersion = MutableStateFlow(0L)
    val historyVersion: StateFlow<Long> = _historyVersion.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val ctrl = mediaController
            val bufferingOrIdle = ctrl == null ||
                ctrl.playbackState == Player.STATE_BUFFERING ||
                ctrl.playbackState == Player.STATE_IDLE
            _state.update { it.copy(isPlaying = if (bufferingOrIdle) false else isPlaying) }
            if (isPlaying && !bufferingOrIdle) {
                startPositionPolling()
                _state.value.currentTrack?.let { cur ->
                    if (lastRecordedVideoId != cur.videoId) {
                        refreshLikeStateAndRecordPlay(cur)
                    }
                }
            } else {
                stopPositionPolling()
                persistSession()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val ctrl = mediaController
            val dur = ctrl?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
            val playing = if (buffering || playbackState == Player.STATE_IDLE) {
                false
            } else {
                ctrl?.isPlaying ?: _state.value.isPlaying
            }
            _state.update { it.copy(isBuffering = buffering, isPlaying = playing, durationMs = dur) }
            if (playbackState == Player.STATE_READY) {
                _state.update { it.copy(errorMessage = null) }
            }
            if (playbackState == Player.STATE_ENDED) {
                maybeExtendQueueForAutoplay(resumeIfEnded = true)
            }
            if (playing) startPositionPolling() else stopPositionPolling()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val ctrl = mediaController ?: return
            val index = ctrl.currentMediaItemIndex
            syncQueueFromRustIndex(index)
            val track = _state.value.queue.getOrNull(index) ?: mediaItem?.toTrackFallback()
            if (track != null) {
                val cachedQuality = ChunkedYoutubeDataSource.lastStreamQuality.value
                    ?.takeIf { it.first == track.videoId }?.second
                _positionMs.value = 0L
                _state.update {
                    it.copy(
                        currentTrack = track,
                        currentIndex = index,
                        durationMs = track.durationMs?.toLong() ?: 0L,
                        streamQualityLabel = cachedQuality,
                        errorMessage = null
                    )
                }
                refreshLikeStateAndRecordPlay(track)
                persistSession()
                maybeExtendQueueForAutoplay()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode.toRustRepeat()) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val has403 = generateSequence<Throwable>(error) { it.cause }
                .any { it.message?.contains("403") == true }
            val msg = if (has403) {
                "Límite temporal HTTP 403 de YouTube al saltar en esta red. Espera unos minutos o prueba con datos móviles."
            } else {
                "Error al reproducir: ${error.localizedMessage ?: error.errorCodeName}"
            }
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = msg
                )
            }
        }
    }

    fun connect() {
        scope.launch {
            ChunkedYoutubeDataSource.lastStreamQuality.collect { pair ->
                if (pair != null && pair.first == _state.value.currentTrack?.videoId) {
                    _state.update { it.copy(streamQualityLabel = pair.second) }
                }
            }
        }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync()
        controllerFuture?.addListener(
            {
                try {
                    val ctrl = controllerFuture?.get() ?: return@addListener
                    mediaController = ctrl
                    ctrl.addListener(playerListener)
                    syncInitialState(ctrl)
                } catch (_: Exception) {
                    // ignore connection failure cleanly
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun syncInitialState(ctrl: MediaController) {
        val qs = engine.queueState()
        val idx = ctrl.currentMediaItemIndex.takeIf { it in qs.tracks.indices } ?: qs.currentIndex
        val current = qs.tracks.getOrNull(idx) ?: ctrl.currentMediaItem?.toTrackFallback()
        _positionMs.value = ctrl.currentPosition.coerceAtLeast(0L)
        _state.update {
            it.copy(
                queue = qs.tracks,
                queueItemIds = newQueueIds(qs.tracks.size),
                currentIndex = idx,
                currentTrack = current,
                isPlaying = ctrl.isPlaying,
                isBuffering = ctrl.playbackState == Player.STATE_BUFFERING,
                durationMs = ctrl.duration.takeIf { d -> d > 0L } ?: (current?.durationMs?.toLong() ?: 0L),
                shuffleEnabled = ctrl.shuffleModeEnabled,
                repeatMode = ctrl.repeatMode.toRustRepeat()
            )
        }
        if (current != null) {
            refreshLikeState(current.videoId)
            if (ctrl.isPlaying) startPositionPolling()
            return
        }
        if (ctrl.isPlaying) {
            startPositionPolling()
            return
        }
        // Restore last listening session paused so the MiniPlayer stays across app closes
        if (ctrl.mediaItemCount == 0 && qs.tracks.isEmpty()) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { PlaybackSessionStore.load(context) }
                    ?: return@launch
                val liveCtrl = mediaController ?: return@launch
                if (liveCtrl.mediaItemCount > 0 || _state.value.queue.isNotEmpty()) return@launch
                val restoredQs = engine.queueSet(saved.tracks, saved.currentIndex)
                val curTrack = restoredQs.tracks.getOrNull(saved.currentIndex) ?: return@launch
                liveCtrl.shuffleModeEnabled = saved.shuffle
                liveCtrl.repeatMode = saved.repeatMode.toPlayerRepeat()
                liveCtrl.setMediaItems(
                    restoredQs.tracks.map { it.toMediaItem() },
                    saved.currentIndex,
                    saved.positionMs
                )
                liveCtrl.prepare()
                _positionMs.value = saved.positionMs
                _state.update {
                    it.copy(
                        queue = restoredQs.tracks,
                        queueItemIds = newQueueIds(restoredQs.tracks.size),
                        currentIndex = saved.currentIndex,
                        currentTrack = curTrack,
                        isPlaying = false,
                        isBuffering = false,
                        durationMs = curTrack.durationMs?.toLong() ?: 0L,
                        shuffleEnabled = saved.shuffle,
                        repeatMode = saved.repeatMode
                    )
                }
                refreshLikeState(curTrack.videoId)
            }
        }
    }

    private fun needsStudioCheck(track: Track): Boolean {
        if (!AppSettingsStore.current.preferStudioAudio) return false
        if (track.isVideo) return true
        val lower = track.title.lowercase()
        return lower.contains("official video") ||
            lower.contains("official music video") ||
            lower.contains("music video") ||
            lower.contains("video oficial") ||
            lower.contains("vídeo oficial") ||
            lower.contains("videoclip") ||
            lower.contains("visualizer") ||
            lower.contains("(video)") ||
            lower.contains("[video]")
    }

    fun setPreferredAudioOutputDevice(deviceId: Int?) {
        AudioOutputManager.setSelectedDeviceId(deviceId)
        val ctrl = mediaController ?: return
        val args = Bundle().apply {
            putInt(PlaybackService.EXTRA_DEVICE_ID, deviceId ?: -1)
        }
        runCatching {
            ctrl.sendCustomCommand(
                SessionCommand(PlaybackService.ACTION_SET_AUDIO_OUTPUT_DEVICE, Bundle.EMPTY),
                args
            )
        }
    }

    fun playTrack(track: Track, autoRadio: Boolean = true) {
        queueEpoch++
        lastAutoplaySeedId = null
        val epoch = queueEpoch
        if (needsStudioCheck(track)) {
            _positionMs.value = 0L
            _state.update {
                it.copy(
                    currentTrack = track,
                    isBuffering = true,
                    errorMessage = null
                )
            }
            scope.launch {
                val resolved = withContext(Dispatchers.IO) {
                    runCatching { engine.resolveStudioTrack(track) }.getOrDefault(track)
                }
                if (epoch != queueEpoch) return@launch
                startSingleTrackInternal(resolved, autoRadio, epoch)
            }
            return
        }
        startSingleTrackInternal(track, autoRadio, epoch)
    }

    private fun startSingleTrackInternal(track: Track, autoRadio: Boolean, epoch: Long) {
        val qs = engine.queueSet(listOf(track), 0)
        _positionMs.value = 0L
        _state.update {
            it.copy(
                queue = qs.tracks,
                queueItemIds = newQueueIds(qs.tracks.size),
                currentIndex = 0,
                currentTrack = track,
                durationMs = track.durationMs?.toLong() ?: 0L,
                errorMessage = null
            )
        }
        val ctrl = mediaController
        if (ctrl != null) {
            ctrl.setMediaItems(listOf(track.toMediaItem()), 0, 0L)
            ctrl.prepare()
            ctrl.play()
        }
        refreshLikeStateAndRecordPlay(track)
        persistSession()

        if (autoRadio) {
            scope.launch {
                val radio = withContext(Dispatchers.IO) {
                    runCatching { engine.getRadioQueue(track.videoId) }.getOrDefault(emptyList())
                }
                if (epoch != queueEpoch || _state.value.currentTrack?.videoId != track.videoId) return@launch
                val existingIds = _state.value.queue.mapTo(HashSet()) { it.videoId }
                val filtered = radio.distinctBy { it.videoId }.filter { it.videoId !in existingIds }
                if (filtered.isNotEmpty()) {
                    val updated = engine.queueAppend(filtered)
                    mediaController?.addMediaItems(filtered.map { it.toMediaItem() })
                    _state.update {
                        it.copy(
                            queue = updated.tracks,
                            queueItemIds = reconcileIds(it.queueItemIds + newQueueIds(filtered.size), updated.tracks.size)
                        )
                    }
                    TrackPreloader.preloadUpcoming(
                        context,
                        engine,
                        updated.tracks,
                        updated.currentIndex,
                        updated.repeatMode,
                        updated.shuffle
                    )
                    persistSession()
                }
            }
        }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        queueEpoch++
        lastAutoplaySeedId = null
        val epoch = queueEpoch
        val safeStart = startIndex.coerceIn(0, tracks.lastIndex)
        val initialTrack = tracks[safeStart]
        if (needsStudioCheck(initialTrack)) {
            _positionMs.value = 0L
            _state.update {
                it.copy(
                    currentTrack = initialTrack,
                    isBuffering = true,
                    errorMessage = null
                )
            }
            scope.launch {
                val resolvedFirst = withContext(Dispatchers.IO) {
                    runCatching { engine.resolveStudioTrack(initialTrack) }.getOrDefault(initialTrack)
                }
                if (epoch != queueEpoch) return@launch
                val adjusted = tracks.toMutableList().apply { this[safeStart] = resolvedFirst }
                startTrackListInternal(adjusted, safeStart, shuffle, epoch)
            }
            return
        }
        startTrackListInternal(tracks, safeStart, shuffle, epoch)
    }

    private fun startTrackListInternal(tracks: List<Track>, safeStart: Int, shuffle: Boolean, epoch: Long) {
        val qs = engine.queueSet(tracks, safeStart)
        val track = qs.tracks[safeStart]
        _positionMs.value = 0L
        _state.update {
            it.copy(
                queue = qs.tracks,
                queueItemIds = newQueueIds(qs.tracks.size),
                currentIndex = safeStart,
                currentTrack = track,
                shuffleEnabled = shuffle,
                durationMs = track.durationMs?.toLong() ?: 0L,
                errorMessage = null
            )
        }
        val ctrl = mediaController
        if (ctrl != null) {
            ctrl.shuffleModeEnabled = shuffle
            ctrl.setMediaItems(qs.tracks.map { it.toMediaItem() }, safeStart, 0L)
            ctrl.prepare()
            ctrl.play()
        }
        refreshLikeStateAndRecordPlay(track)
        persistSession()
        maybeExtendQueueForAutoplay()

        // Silently upgrade upcoming video tracks in the background (never interrupts active track)
        if (AppSettingsStore.current.preferStudioAudio) {
            val upcomingVideos = qs.tracks.mapIndexedNotNull { idx, tr ->
                if (idx != safeStart && needsStudioCheck(tr)) idx to tr else null
            }.take(6)
            if (upcomingVideos.isNotEmpty()) {
                scope.launch {
                    for ((idx, tr) in upcomingVideos) {
                        if (epoch != queueEpoch) break
                        val resolved = withContext(Dispatchers.IO) {
                            runCatching { engine.resolveStudioTrack(tr) }.getOrDefault(tr)
                        }
                        if (epoch != queueEpoch) break
                        if (resolved.videoId != tr.videoId) {
                            val liveCtrl = mediaController ?: break
                            val curQ = _state.value.queue
                            val liveIdx = curQ.indexOfFirst { it.videoId == tr.videoId }
                            if (liveIdx in curQ.indices && liveIdx != liveCtrl.currentMediaItemIndex) {
                                val updatedQ = curQ.toMutableList().apply { this[liveIdx] = resolved }
                                engine.queueSet(updatedQ, liveCtrl.currentMediaItemIndex)
                                liveCtrl.replaceMediaItem(liveIdx, resolved.toMediaItem())
                                _state.update { it.copy(queue = updatedQ) }
                            }
                        }
                    }
                }
            }
        }
    }

    fun playNext(track: Track) {
        val ctrl = mediaController
        if (_state.value.queue.isEmpty() || ctrl == null) {
            playTrack(track, autoRadio = true)
            return
        }
        val insertPos = (ctrl.currentMediaItemIndex + 1).coerceIn(0, ctrl.mediaItemCount)
        val qs = engine.queuePlayNext(track)
        _state.update { st ->
            val nextIds = st.queueItemIds.toMutableList()
            val pos = insertPos.coerceIn(0, nextIds.size)
            nextIds.add(pos, queueIdCounter.getAndIncrement())
            st.copy(
                queue = qs.tracks,
                queueItemIds = reconcileIds(nextIds, qs.tracks.size)
            )
        }
        ctrl.addMediaItem(insertPos, track.toMediaItem())
        persistSession()
    }

    fun addToQueue(track: Track): Boolean {
        val ctrl = mediaController
        if (_state.value.queue.isEmpty() || ctrl == null) {
            playTrack(track, autoRadio = true)
            return true
        }
        val prevSize = _state.value.queue.size
        val qs = engine.queueAppend(listOf(track))
        // Avoid desynchronizing ExoPlayer and Rust queue indices if track was already queued
        if (qs.tracks.size == prevSize) {
            return false
        }
        _state.update { st ->
            st.copy(
                queue = qs.tracks,
                queueItemIds = reconcileIds(st.queueItemIds + queueIdCounter.getAndIncrement(), qs.tracks.size)
            )
        }
        ctrl.addMediaItem(track.toMediaItem())
        persistSession()
        return true
    }

    fun removeFromQueue(index: Int) {
        val ctrl = mediaController ?: return
        if (index !in 0 until ctrl.mediaItemCount) return
        val qs = engine.queueRemove(index)
        ctrl.removeMediaItem(index)
        _state.update { st ->
            val nextIds = st.queueItemIds.toMutableList()
            if (index in nextIds.indices) nextIds.removeAt(index)
            st.copy(
                queue = qs.tracks,
                queueItemIds = reconcileIds(nextIds, qs.tracks.size),
                currentIndex = qs.currentIndex,
                currentTrack = qs.tracks.getOrNull(qs.currentIndex)
            )
        }
        TrackPreloader.preloadUpcoming(context, engine, qs.tracks, qs.currentIndex, qs.repeatMode, qs.shuffle)
        persistSession()
        maybeExtendQueueForAutoplay()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val ctrl = mediaController ?: return
        if (fromIndex == toIndex || fromIndex !in 0 until ctrl.mediaItemCount || toIndex !in 0 until ctrl.mediaItemCount) {
            return
        }
        val qs = engine.queueMove(fromIndex, toIndex)
        ctrl.moveMediaItem(fromIndex, toIndex)
        _state.update { st ->
            val nextIds = st.queueItemIds.toMutableList()
            if (fromIndex in nextIds.indices && toIndex in nextIds.indices) {
                val moved = nextIds.removeAt(fromIndex)
                nextIds.add(toIndex, moved)
            }
            st.copy(
                queue = qs.tracks,
                queueItemIds = reconcileIds(nextIds, qs.tracks.size),
                currentIndex = qs.currentIndex,
                currentTrack = qs.tracks.getOrNull(qs.currentIndex)
            )
        }
        TrackPreloader.preloadUpcoming(context, engine, qs.tracks, qs.currentIndex, qs.repeatMode, qs.shuffle)
        persistSession()
        maybeExtendQueueForAutoplay()
    }

    fun moveTrackToPlayNext(index: Int): Boolean {
        val st = _state.value
        val curIdx = st.currentIndex
        if (index !in st.queue.indices || curIdx !in st.queue.indices || index == curIdx) return false
        val target = if (index < curIdx) curIdx else curIdx + 1
        if (index != target && target in st.queue.indices) {
            moveQueueItem(index, target)
        }
        return true
    }

    private fun maybeExtendQueueForAutoplay(resumeIfEnded: Boolean = false) {
        if (!AppSettingsStore.current.autoplayEnabled) return
        if (_state.value.repeatMode != RepeatMode.OFF) return
        if (isExtendingAutoplay) return
        val q = _state.value.queue
        val idx = _state.value.currentIndex
        if (q.isEmpty() || idx < 0) return
        val remaining = q.lastIndex - idx
        if (remaining > 3) return
        val seed = q.lastOrNull() ?: return
        if (seed.videoId == lastAutoplaySeedId) return

        val epoch = queueEpoch
        isExtendingAutoplay = true
        lastAutoplaySeedId = seed.videoId

        scope.launch {
            try {
                val radio = withContext(Dispatchers.IO) {
                    runCatching { engine.getRadioQueue(seed.videoId) }.getOrDefault(emptyList())
                }
                if (epoch != queueEpoch) return@launch
                val currentQueue = _state.value.queue
                val existingIds = currentQueue.mapTo(HashSet()) { it.videoId }
                val fresh = radio.distinctBy { it.videoId }.filter { it.videoId !in existingIds }
                if (fresh.isEmpty()) return@launch
                val prevCount = currentQueue.size
                val updated = engine.queueAppend(fresh)
                val ctrl = mediaController
                ctrl?.addMediaItems(fresh.map { it.toMediaItem() })
                _state.update {
                    it.copy(
                        queue = updated.tracks,
                        queueItemIds = reconcileIds(it.queueItemIds + newQueueIds(fresh.size), updated.tracks.size)
                    )
                }
                TrackPreloader.preloadUpcoming(
                    context,
                    engine,
                    updated.tracks,
                    updated.currentIndex,
                    updated.repeatMode,
                    updated.shuffle
                )
                if ((resumeIfEnded || ctrl?.playbackState == Player.STATE_ENDED) && ctrl != null && prevCount < ctrl.mediaItemCount) {
                    ctrl.seekToDefaultPosition(prevCount)
                    ctrl.prepare()
                    ctrl.play()
                }
            } finally {
                isExtendingAutoplay = false
            }
        }
    }

    fun skipToQueueIndex(index: Int) {
        val ctrl = mediaController ?: return
        if (index !in 0 until ctrl.mediaItemCount) return
        engine.queueSetIndex(index)
        ctrl.seekToDefaultPosition(index)
        ctrl.play()
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
    }

    fun skipNext() {
        val ctrl = mediaController ?: return
        if (ctrl.hasNextMediaItem()) ctrl.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val ctrl = mediaController ?: return
        if (ctrl.currentPosition > 4_000L) {
            ctrl.seekTo(0L)
        } else if (ctrl.hasPreviousMediaItem()) {
            ctrl.seekToPreviousMediaItem()
        } else {
            ctrl.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        _positionMs.value = target
        _state.update {
            it.copy(
                isBuffering = true,
                errorMessage = null
            )
        }
        mediaController?.seekTo(target)
    }

    fun getCurrentPositionMs(): Long {
        return mediaController?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value
    }

    fun toggleShuffle() {
        val ctrl = mediaController ?: return
        val newVal = !ctrl.shuffleModeEnabled
        ctrl.shuffleModeEnabled = newVal
        engine.queueToggleShuffle()
        _state.update { it.copy(shuffleEnabled = newVal) }
        persistSession()
    }

    fun cycleRepeatMode() {
        val ctrl = mediaController ?: return
        val qs = engine.queueCycleRepeat()
        ctrl.repeatMode = qs.repeatMode.toPlayerRepeat()
        _state.update { it.copy(repeatMode = qs.repeatMode) }
        persistSession()
    }

    fun toggleLikeCurrent() {
        val track = _state.value.currentTrack ?: return
        scope.launch {
            val liked = withContext(Dispatchers.IO) {
                runCatching { engine.toggleLike(track) }.getOrNull()
            }
            if (liked != null) {
                if (liked) {
                    AppScreenCache.sessionUnlikedIds.remove(track.videoId)
                    AppScreenCache.libraryLiked = listOf(track) +
                        AppScreenCache.libraryLiked.orEmpty().filterNot { it.videoId == track.videoId }
                } else {
                    AppScreenCache.sessionUnlikedIds.add(track.videoId)
                    AppScreenCache.libraryLiked = AppScreenCache.libraryLiked
                        ?.filterNot { it.videoId == track.videoId }
                }
                _state.update { it.copy(isCurrentLiked = liked) }
            }
        }
    }

    fun refreshLikeState(videoId: String) {
        scope.launch {
            val liked = withContext(Dispatchers.IO) {
                runCatching { engine.isLiked(videoId) }.getOrDefault(false)
            }
            if (_state.value.currentTrack?.videoId == videoId) {
                _state.update { it.copy(isCurrentLiked = liked) }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun refreshLikeStateAndRecordPlay(track: Track) {
        refreshLikeState(track.videoId)
        val st = _state.value
        TrackPreloader.preloadUpcoming(context, engine, st.queue, st.currentIndex, st.repeatMode, st.shuffleEnabled)

        if (lastRecordedVideoId != track.videoId) {
            lastRecordedVideoId = track.videoId
            AppScreenCache.libraryHistory = (
                listOf(track) + AppScreenCache.libraryHistory.orEmpty().filterNot { it.videoId == track.videoId }
                ).take(150)
            watchtimeJob?.cancel()
            scope.launch(Dispatchers.IO) {
                runCatching { engine.recordPlay(track) }
                _historyVersion.value = _historyVersion.value + 1L
                runCatching { engine.reportPlaybackStart(track.videoId) }
            }
            watchtimeJob = scope.launch {
                delay(10_000L)
                if (_state.value.currentTrack?.videoId == track.videoId && _state.value.isPlaying) {
                    withContext(Dispatchers.IO) {
                        runCatching { engine.reportWatchtime(track.videoId, 10u) }
                    }
                }
                delay(20_000L)
                if (_state.value.currentTrack?.videoId == track.videoId && _state.value.isPlaying) {
                    withContext(Dispatchers.IO) {
                        runCatching { engine.reportWatchtime(track.videoId, 30u) }
                    }
                }
            }
        }
    }

    private fun syncQueueFromRustIndex(index: Int) {
        if (index >= 0) {
            engine.queueSetIndex(index)
        }
    }

    private fun persistSession() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value
        val snapshotTracks = st.queue
        val idx = st.currentIndex
        val shuf = st.shuffleEnabled
        val rep = st.repeatMode
        scope.launch(Dispatchers.IO) {
            PlaybackSessionStore.save(context, snapshotTracks, idx, pos, shuf, rep)
        }
    }

    private fun startPositionPolling() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            var tick = 0
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    _positionMs.value = pos
                    val dur = ctrl.duration.takeIf { it > 0L }
                    if (dur != null && dur != _state.value.durationMs) {
                        _state.update { it.copy(durationMs = dur) }
                    }
                    tick++
                    if (tick % 10 == 0) {
                        val idx = _state.value.currentIndex
                        PlaybackSessionStore.updatePosition(context, idx, pos)
                    }
                }
                delay(500L)
            }
        }
    }

    private fun stopPositionPolling() {
        positionJob?.cancel()
        positionJob = null
    }

    fun release() {
        val st = _state.value
        if (st.queue.isNotEmpty()) {
            val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value
            PlaybackSessionStore.save(context, st.queue, st.currentIndex, pos, st.shuffleEnabled, st.repeatMode)
        }
        stopPositionPolling()
        watchtimeJob?.cancel()
        TrackPreloader.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
        scope.cancel()
    }
}

private fun Track.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putString("duration_text", durationText)
        putString("album_browse_id", albumBrowseId)
        putString("artist_browse_id", artists.firstOrNull()?.browseId)
        putLong("duration_ms", durationMs?.toLong() ?: 0L)
        putBoolean("is_video", isVideo)
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artistDisplay)
        .setAlbumTitle(albumTitle)
        .setArtworkUri(thumbnailUrl?.let { Uri.parse(it) })
        .setExtras(extras)
        .build()

    return MediaItem.Builder()
        .setMediaId(videoId)
        .setUri(PlaybackService.streamUri(videoId))
        .setCustomCacheKey(videoId)
        .setMediaMetadata(metadata)
        .build()
}

private fun MediaItem.toTrackFallback(): Track {
    val md = mediaMetadata
    val extras = md.extras
    val artistName = md.artist?.toString().orEmpty()
    val artistId = extras?.getString("artist_browse_id")
    val durMs = extras?.getLong("duration_ms", 0L)?.takeIf { it > 0L }?.toULong()
    return Track(
        videoId = mediaId,
        title = md.title?.toString().orEmpty(),
        artists = if (artistName.isNotEmpty()) listOf(ArtistRef(artistName, artistId)) else emptyList(),
        artistDisplay = artistName,
        albumTitle = md.albumTitle?.toString(),
        albumBrowseId = extras?.getString("album_browse_id"),
        durationText = extras?.getString("duration_text"),
        durationMs = durMs,
        thumbnailUrl = md.artworkUri?.toString(),
        isExplicit = false,
        isVideo = extras?.getBoolean("is_video", false) ?: false
    )
}

private fun Int.toRustRepeat(): RepeatMode = when (this) {
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    else -> RepeatMode.OFF
}

private fun RepeatMode.toPlayerRepeat(): Int = when (this) {
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
}
