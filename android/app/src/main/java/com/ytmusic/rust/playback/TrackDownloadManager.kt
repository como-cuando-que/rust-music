package com.ytmusic.rust.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.ytmusic.rust.data.AppSettingsStore
import com.ytmusic.rust.data.AutoDownloadRegenerateInterval
import com.ytmusic.rust.data.CoverStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import uniffi.ytmusic_core.DownloadOrigin
import uniffi.ytmusic_core.DownloadStatus
import uniffi.ytmusic_core.DownloadedTrack
import uniffi.ytmusic_core.StreamInfo
import uniffi.ytmusic_core.Track
import uniffi.ytmusic_core.YtMusicEngine
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class DownloadsStats(
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val manualCount: Int = 0,
    val autoCount: Int = 0,
    val activeCount: Int = 0,
    val totalSizeBytes: Long = 0L
)

/**
 * Manages permanent offline music downloads stored under `filesDir/downloads/`
 * (strictly outside ExoPlayer's LRU `SimpleCache`, so downloaded songs are never evicted).
 *
 * Enforces the exclusive local Downloads playlist rules:
 * - Manual downloads are enabled by default and always appended to the exclusive playlist.
 * - Promoting an existing AUTO track to MANUAL protects it from auto-regeneration.
 * - Auto-download fills `max(0, limit - total)` with minimum limit `50`.
 * - Regeneration supports keeping manual downloads or wiping the entire list.
 */
object TrackDownloadManager {
    private const val TAG = "TrackDownloads"
    private const val CHUNK_BYTES = 1024L * 1024L // 1 MB bounded ranges (avoids HTTP 403)
    private const val FALLBACK_CHUNK_BYTES = 512L * 1024L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrency = Semaphore(2)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private var appContext: Context? = null
    private var engineRef: YtMusicEngine? = null

    private val _downloads = MutableStateFlow<Map<String, DownloadedTrack>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadedTrack>> = _downloads.asStateFlow()

    private val _activeProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val activeProgress: StateFlow<Map<String, Float>> = _activeProgress.asStateFlow()

    private val _autoSyncMessage = MutableStateFlow<String?>(null)
    val autoSyncMessage: StateFlow<String?> = _autoSyncMessage.asStateFlow()

    private val _isRegenerating = MutableStateFlow(false)
    val isRegenerating: StateFlow<Boolean> = _isRegenerating.asStateFlow()

    private val _downloadsVersion = MutableStateFlow(0L)
    val downloadsVersion: StateFlow<Long> = _downloadsVersion.asStateFlow()

    private val _stats = MutableStateFlow(DownloadsStats())
    val stats: StateFlow<DownloadsStats> = _stats.asStateFlow()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private fun audioDir(context: Context): File =
        File(context.filesDir, "downloads/audio").apply { mkdirs() }

    private fun coversDir(context: Context): File =
        File(context.filesDir, "downloads/covers").apply { mkdirs() }

    private fun animatedDir(context: Context): File =
        File(context.filesDir, "downloads/animated").apply { mkdirs() }

    private fun safeFileKey(videoId: String): String =
        videoId.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun init(context: Context, engine: YtMusicEngine) {
        if (appContext != null) return
        appContext = context.applicationContext
        engineRef = engine
        scope.launch {
            reloadFromDbAndRepair()
            resumePendingDownloads()
        }
    }

    fun isWifiConnected(context: Context? = appContext): Boolean {
        val ctx = context ?: return false
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(false)
    }

    fun isDownloaded(videoId: String): Boolean = getCompletedAudioFile(videoId) != null

    fun getCompletedAudioFile(videoId: String): Pair<File, DownloadedTrack>? {
        val rec = _downloads.value[videoId] ?: return null
        if (rec.status != DownloadStatus.COMPLETED) return null
        val path = rec.filePath ?: return null
        val file = File(path)
        return if (file.exists() && file.length() > 0L) file to rec else null
    }

    fun getCompletedCoverFile(videoId: String): File? {
        val rec = _downloads.value[videoId] ?: return null
        val path = rec.coverPath ?: return null
        val file = File(path)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun getCompletedAnimatedCoverFile(videoId: String): File? {
        val rec = _downloads.value[videoId] ?: return null
        val path = rec.animatedCoverPath ?: return null
        val file = File(path)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun onNetworkRestored() {
        checkScheduledRegeneration()
        resumePendingDownloads()
        syncAutoDownloadsIfNeeded()
    }

    private fun computeAndPublishStats(map: Map<String, DownloadedTrack>) {
        var completed = 0
        var manual = 0
        var auto = 0
        var active = 0
        var totalBytes = 0L
        for (d in map.values) {
            if (d.status == DownloadStatus.COMPLETED) completed++
            if (d.status == DownloadStatus.QUEUED || d.status == DownloadStatus.DOWNLOADING) active++
            if (d.origin == DownloadOrigin.MANUAL) manual++ else auto++
            totalBytes += d.fileSizeBytes.toLong()
        }
        _stats.value = DownloadsStats(
            totalCount = map.size,
            completedCount = completed,
            manualCount = manual,
            autoCount = auto,
            activeCount = active,
            totalSizeBytes = totalBytes
        )
    }

    private fun reloadFromDbAndRepair() {
        val engine = engineRef ?: return
        val rows = runCatching { engine.getDownloadedTracks() }.getOrDefault(emptyList())
        val map = LinkedHashMap<String, DownloadedTrack>(rows.size)
        for (item in rows) {
            var fixed = item
            if (item.status == DownloadStatus.COMPLETED) {
                val f = item.filePath?.let(::File)
                if (f == null || !f.exists() || f.length() <= 0L) {
                    runCatching {
                        engine.updateDownloadStatus(
                            item.track.videoId,
                            DownloadStatus.QUEUED,
                            null,
                            null,
                            null,
                            0uL,
                            0uL
                        )
                    }
                    fixed = item.copy(status = DownloadStatus.QUEUED)
                }
            } else if (item.status == DownloadStatus.DOWNLOADING) {
                // App stopped mid-download -> re-queue cleanly
                runCatching {
                    engine.updateDownloadStatus(
                        item.track.videoId,
                        DownloadStatus.QUEUED,
                        null,
                        null,
                        null,
                        0uL,
                        0uL
                    )
                }
                fixed = item.copy(status = DownloadStatus.QUEUED)
            }
            map[fixed.track.videoId] = fixed
        }
        _downloads.value = map
        computeAndPublishStats(map)
        _downloadsVersion.value = _downloadsVersion.value + 1L
    }

    private fun resumePendingDownloads() {
        val settings = AppSettingsStore.current
        if (settings.downloadWifiOnly && !isWifiConnected()) return
        val pending = _downloads.value.values.filter {
            it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.FAILED
        }
        for (item in pending) {
            enqueueWorker(item.track)
        }
    }

    /**
     * Downloads a single track manually (or promotes an existing AUTO track to MANUAL).
     * Always ensures it is inside the exclusive local Downloads playlist.
     * Returns a user-facing status message.
     */
    suspend fun downloadManual(track: Track): String = withContext(Dispatchers.IO) {
        val engine = engineRef ?: return@withContext "Motor no disponible"
        val prev = _downloads.value[track.videoId]
        val registered = runCatching {
            engine.registerDownloadTrack(track, DownloadOrigin.MANUAL)
        }.getOrElse {
            return@withContext "Error al registrar descarga: ${it.message}"
        }
        updateLocalEntry(registered)

        if (prev?.status == DownloadStatus.COMPLETED && getCompletedAudioFile(track.videoId) != null) {
            return@withContext if (prev.origin == DownloadOrigin.AUTO) {
                "Guardada como descarga propia (protegida al renovar)"
            } else {
                "Ya está descargada en «Descargas»"
            }
        }

        val wifiBlocked = AppSettingsStore.current.downloadWifiOnly && !isWifiConnected()
        if (wifiBlocked) {
            return@withContext "Añadida a Descargas (esperando Wi-Fi)"
        }
        enqueueWorker(track)
        if (prev?.origin == DownloadOrigin.AUTO) {
            "Promovida a descarga propia y descargando"
        } else {
            "Descargando y añadida a «Descargas»"
        }
    }

    suspend fun downloadManualBatch(tracks: List<Track>): String = withContext(Dispatchers.IO) {
        val engine = engineRef ?: return@withContext "Motor no disponible"
        if (tracks.isEmpty()) return@withContext "No hay canciones para descargar"

        var addedCount = 0
        for (tr in tracks) {
            val reg = runCatching { engine.registerDownloadTrack(tr, DownloadOrigin.MANUAL) }.getOrNull()
            if (reg != null) {
                updateLocalEntry(reg)
                if (reg.status != DownloadStatus.COMPLETED || getCompletedAudioFile(tr.videoId) == null) {
                    addedCount++
                }
            }
        }
        val wifiBlocked = AppSettingsStore.current.downloadWifiOnly && !isWifiConnected()
        if (wifiBlocked) {
            return@withContext "${tracks.size} canciones añadidas a Descargas (esperando Wi-Fi)"
        }
        for (tr in tracks) {
            val cur = _downloads.value[tr.videoId]
            if (cur != null && cur.status != DownloadStatus.COMPLETED) {
                enqueueWorker(tr)
            }
        }
        if (addedCount > 0) {
            "Descargando $addedCount canciones en «Descargas»"
        } else {
            "Todas las canciones ya estaban descargadas"
        }
    }

    suspend fun removeDownload(videoId: String): Boolean = withContext(Dispatchers.IO) {
        val engine = engineRef ?: return@withContext false
        activeJobs.remove(videoId)?.cancel()
        _activeProgress.update { it - videoId }

        val removed = runCatching { engine.removeDownloadedTrack(videoId) }.getOrNull()
        deleteFilesForRecord(removed, videoId)
        _downloads.update { cur ->
            (cur - videoId).also(::computeAndPublishStats)
        }
        _downloadsVersion.value = _downloadsVersion.value + 1L
        true
    }

    fun syncAutoDownloadsIfNeeded(extraExcludeIds: List<String> = emptyList()) {
        scope.launch {
            runAutoSync(extraExcludeIds)
        }
    }

    private suspend fun runAutoSync(extraExcludeIds: List<String>) {
        val engine = engineRef ?: return
        val settings = AppSettingsStore.current
        if (!settings.autoDownloadEnabled) {
            _autoSyncMessage.value = null
            return
        }
        val limit = settings.autoDownloadLimit.coerceAtLeast(50)
        runCatching { engine.ensureDownloadsPlaylist() }
        val deficit = runCatching { engine.computeAutoDownloadDeficit(limit.toUInt()) }.getOrDefault(0u).toInt()
        if (deficit <= 0) {
            _autoSyncMessage.value = null
            resumePendingDownloads()
            return
        }

        if (settings.downloadWifiOnly && !isWifiConnected()) {
            _autoSyncMessage.value = "Faltan $deficit canciones automáticas (esperando Wi-Fi)"
            return
        }

        _autoSyncMessage.value = "Buscando $deficit canciones para la playlist automática…"
        val candidates = runCatching {
            engine.collectAutoDownloadCandidates(
                deficit.toUInt(),
                settings.autoDownloadIncludeRecommendations,
                extraExcludeIds
            )
        }.getOrDefault(emptyList())

        if (candidates.isEmpty()) {
            _autoSyncMessage.value = if (!settings.autoDownloadIncludeRecommendations) {
                val curTotal = _downloads.value.count { it.value.status != DownloadStatus.FAILED }
                if (curTotal in 1 until limit) {
                    "$curTotal canciones de tus Me gusta y más reproducidas (activa recomendaciones para llegar a $limit)"
                } else if (curTotal == 0) {
                    "Sin Me gusta ni historial aún (activa «Combinar con recomendaciones»)"
                } else {
                    null
                }
            } else {
                "No se encontraron suficientes canciones nuevas"
            }
            return
        }

        for (tr in candidates) {
            val reg = runCatching { engine.registerDownloadTrack(tr, DownloadOrigin.AUTO) }.getOrNull()
            if (reg != null) {
                updateLocalEntry(reg)
                enqueueWorker(tr)
            }
        }
        refreshAutoSyncBanner()
    }

    fun checkScheduledRegeneration() {
        val settings = AppSettingsStore.current
        if (!settings.autoDownloadEnabled) return
        val interval = settings.autoDownloadRegenerateInterval
        if (interval == AutoDownloadRegenerateInterval.NEVER || interval.intervalMs <= 0L) return
        val now = System.currentTimeMillis()
        if (settings.lastAutoDownloadRegenMs == 0L) {
            AppSettingsStore.update { it.copy(lastAutoDownloadRegenMs = now) }
            return
        }
        if (now - settings.lastAutoDownloadRegenMs >= interval.intervalMs) {
            scope.launch {
                regenerateAutoPlaylist(includeManual = !settings.autoDownloadRegenKeepManual)
            }
        }
    }

    suspend fun regenerateAutoPlaylist(includeManual: Boolean): Int = withContext(Dispatchers.IO) {
        val engine = engineRef ?: return@withContext 0
        if (_isRegenerating.value) return@withContext 0
        _isRegenerating.value = true
        try {
            val oldAutoIds = _downloads.value.values
                .filter { it.origin == DownloadOrigin.AUTO }
                .map { it.track.videoId }

            // Cancel active jobs for entries being wiped
            val idsToCancel = if (includeManual) {
                _downloads.value.keys.toList()
            } else {
                oldAutoIds
            }
            for (id in idsToCancel) {
                activeJobs.remove(id)?.cancel()
            }
            _activeProgress.update { cur ->
                val mutable = cur.toMutableMap()
                idsToCancel.forEach { mutable.remove(it) }
                mutable
            }

            val removed = runCatching { engine.clearDownloadsForRegeneration(includeManual) }
                .getOrDefault(emptyList())
            for (item in removed) {
                deleteFilesForRecord(item, item.track.videoId)
            }

            reloadFromDbAndRepair()
            AppSettingsStore.update { it.copy(lastAutoDownloadRegenMs = System.currentTimeMillis()) }

            if (AppSettingsStore.current.autoDownloadEnabled) {
                runAutoSync(extraExcludeIds = oldAutoIds)
            } else {
                _autoSyncMessage.value = null
            }
            removed.size
        } finally {
            _isRegenerating.value = false
        }
    }

    private fun updateLocalEntry(entry: DownloadedTrack) {
        _downloads.update { cur ->
            val next = LinkedHashMap(cur)
            next[entry.track.videoId] = entry
            computeAndPublishStats(next)
            next
        }
        _downloadsVersion.value = _downloadsVersion.value + 1L
    }

    private fun refreshAutoSyncBanner() {
        val cur = _downloads.value.values
        val active = cur.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }
        val completed = cur.count { it.status == DownloadStatus.COMPLETED }
        if (active > 0) {
            val total = cur.size
            _autoSyncMessage.value = "Descargando sin conexión: $completed / $total canciones…"
        } else {
            _autoSyncMessage.value = null
        }
    }

    private fun deleteFilesForRecord(record: DownloadedTrack?, videoId: String) {
        record?.filePath?.let { path ->
            runCatching { File(path).delete() }
        }
        record?.coverPath?.let { path ->
            runCatching { File(path).delete() }
        }
        record?.animatedCoverPath?.let { path ->
            runCatching { File(path).delete() }
        }
        appContext?.let { ctx ->
            val key = safeFileKey(videoId)
            runCatching { File(audioDir(ctx), "$key.audio").delete() }
            runCatching { File(audioDir(ctx), "$key.audio.part").delete() }
            runCatching { File(coversDir(ctx), "$key.jpg").delete() }
            runCatching { File(animatedDir(ctx), "$key.mp4").delete() }
            runCatching { File(animatedDir(ctx), "$key.mp4.part").delete() }
        }
    }

    private fun enqueueWorker(track: Track) {
        val vid = track.videoId
        if (activeJobs[vid]?.isActive == true) return
        val job = scope.launch {
            try {
                concurrency.withPermit {
                    performDownload(track)
                }
            } finally {
                activeJobs.remove(vid)
                _activeProgress.update { it - vid }
                refreshAutoSyncBanner()
            }
        }
        activeJobs[vid] = job
    }

    private fun performDownload(track: Track) {
        val ctx = appContext ?: return
        val engine = engineRef ?: return
        val vid = track.videoId

        // Stop early if track was removed before permit was acquired
        val currentRec = _downloads.value[vid] ?: return
        if (currentRec.status == DownloadStatus.COMPLETED && getCompletedAudioFile(vid) != null) {
            return
        }

        if (AppSettingsStore.current.downloadWifiOnly && !isWifiConnected(ctx)) {
            return
        }

        runCatching {
            engine.updateDownloadStatus(vid, DownloadStatus.DOWNLOADING, null, null, null, 0uL, 0uL)
        }
        updateLocalEntry(currentRec.copy(status = DownloadStatus.DOWNLOADING))
        refreshAutoSyncBanner()

        val key = safeFileKey(vid)
        val finalFile = File(audioDir(ctx), "$key.audio")
        val partFile = File(audioDir(ctx), "$key.audio.part")
        val coverFile = File(coversDir(ctx), "$key.jpg")

        try {
            var info: StreamInfo = engine.getStreamInfo(vid)
            var totalLen = info.contentLength?.toLong() ?: -1L
            var pos = 0L
            var chunkSize = CHUNK_BYTES
            var triedFallback = false

            if (partFile.exists()) partFile.delete()
            RandomAccessFile(partFile, "rw").use { raf ->
                while (true) {
                    val reqLen = if (totalLen > 0L) {
                        minOf(chunkSize, (totalLen - pos).coerceAtLeast(0L))
                    } else {
                        chunkSize
                    }
                    if (totalLen > 0L && pos >= totalLen) break
                    if (reqLen <= 0L) break

                    val endInclusive = pos + reqLen - 1L
                    val req = Request.Builder()
                        .url(info.url)
                        .header("User-Agent", info.userAgent)
                        .header("Range", "bytes=$pos-$endInclusive")
                        .build()

                    val okChunk = httpClient.newCall(req).execute().use { resp ->
                        if (resp.code == 403 && chunkSize > FALLBACK_CHUNK_BYTES) {
                            chunkSize = FALLBACK_CHUNK_BYTES
                            return@use false
                        }
                        if (resp.code == 403 && !triedFallback) {
                            triedFallback = true
                            info = engine.getStreamInfoFallback(vid)
                            info.contentLength?.toLong()?.let { totalLen = it }
                            return@use false
                        }
                        if (!resp.isSuccessful && resp.code != 206) {
                            throw IllegalStateException("HTTP ${resp.code} descargando $vid")
                        }
                        if (totalLen <= 0L) {
                            resp.header("Content-Range")?.substringAfterLast('/')?.trim()?.toLongOrNull()
                                ?.let { totalLen = it }
                        }
                        val body = resp.body ?: throw IllegalStateException("Respuesta vacía")
                        val buf = ByteArray(16 * 1024)
                        val stream = body.byteStream()
                        var gotAny = false
                        while (true) {
                            val r = stream.read(buf)
                            if (r <= 0) break
                            raf.write(buf, 0, r)
                            pos += r
                            gotAny = true
                            if (totalLen > 0L) {
                                _activeProgress.update {
                                    it + (vid to (pos.toFloat() / totalLen.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                        if (!gotAny && totalLen <= 0L) {
                            // Server sent empty EOF
                            totalLen = pos
                        }
                        if (resp.code == 200) {
                            totalLen = pos
                        }
                        true
                    }
                    if (!okChunk) continue
                }
            }

            if (!partFile.exists() || partFile.length() <= 0L) {
                throw IllegalStateException("Archivo descargado vacío")
            }
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            // Download cover artwork best-effort for offline display
            var savedCoverPath: String? = null
            val thumbUrl = track.thumbnailUrl
            if (!thumbUrl.isNullOrBlank()) {
                runCatching {
                    val coverReq = Request.Builder().url(thumbUrl).build()
                    httpClient.newCall(coverReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            resp.body?.byteStream()?.use { input ->
                                FileOutputStream(coverFile).use { output ->
                                    input.copyTo(output)
                                }
                            }
                            if (coverFile.exists() && coverFile.length() > 0L) {
                                savedCoverPath = coverFile.absolutePath
                            }
                        }
                    }
                }
            }

            // Guard against track having been deleted mid-download
            if (!_downloads.value.containsKey(vid)) {
                runCatching { finalFile.delete() }
                runCatching { coverFile.delete() }
                return
            }

            // Step C: Download & persist synced/karaoke lyrics offline (best-effort)
            val settingsNow = AppSettingsStore.current
            val hasLyrics = runCatching {
                engine.prefetchAndSaveOfflineLyrics(
                    vid,
                    track.title,
                    track.artistDisplay,
                    track.durationMs,
                    settingsNow.toLyricsQueryOptions()
                )
            }.getOrDefault(false)

            // Step D: Download animated album cover MP4 offline when enabled (15 MB cap)
            var savedAnimatedPath: String? = null
            val allowAnimatedDownload = settingsNow.animatedCoversEnabled &&
                (!settingsNow.animatedCoversWifiOnly || isWifiConnected(ctx))
            if (allowAnimatedDownload) {
                val animFile = File(animatedDir(ctx), "$key.mp4")
                val animPart = File(animatedDir(ctx), "$key.mp4.part")
                runCatching {
                    val artwork = engine.getAnimatedArtwork(
                        track.title,
                        track.artistDisplay,
                        track.albumTitle
                    )
                    val m3u8Url = if (settingsNow.coverStyle == CoverStyle.APPLE_FULL_BLEED) {
                        artwork?.tallVideoUrl ?: artwork?.squareVideoUrl
                    } else {
                        artwork?.squareVideoUrl ?: artwork?.tallVideoUrl
                    }
                    if (!m3u8Url.isNullOrBlank()) {
                        val mp4Url = engine.resolveAnimatedArtworkMp4Url(m3u8Url)
                        if (!mp4Url.isNullOrBlank()) {
                            val mp4Req = Request.Builder().url(mp4Url).build()
                            httpClient.newCall(mp4Req).execute().use { resp ->
                                if (resp.isSuccessful) {
                                    val len = resp.body?.contentLength() ?: -1L
                                    if (len <= 15L * 1024L * 1024L) {
                                        var written = 0L
                                        val buf = ByteArray(16 * 1024)
                                        var overflow = false
                                        resp.body?.byteStream()?.use { input ->
                                            FileOutputStream(animPart).use { output ->
                                                while (true) {
                                                    val r = input.read(buf)
                                                    if (r <= 0) break
                                                    written += r
                                                    if (written > 15L * 1024L * 1024L) {
                                                        overflow = true
                                                        break
                                                    }
                                                    output.write(buf, 0, r)
                                                }
                                            }
                                        }
                                        if (!overflow && animPart.exists() && animPart.length() > 0L) {
                                            if (animFile.exists()) animFile.delete()
                                            if (!animPart.renameTo(animFile)) {
                                                animPart.copyTo(animFile, overwrite = true)
                                                animPart.delete()
                                            }
                                            savedAnimatedPath = animFile.absolutePath
                                        } else {
                                            animPart.delete()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }.onFailure {
                    runCatching { animPart.delete() }
                }
            }

            if (!_downloads.value.containsKey(vid)) {
                runCatching { finalFile.delete() }
                runCatching { coverFile.delete() }
                savedAnimatedPath?.let { runCatching { File(it).delete() } }
                return
            }

            val sizeBytes = finalFile.length()
            engine.updateDownloadStatus(
                vid,
                DownloadStatus.COMPLETED,
                finalFile.absolutePath,
                savedCoverPath,
                info.mimeType,
                info.bitrate,
                sizeBytes.toULong()
            )
            runCatching {
                engine.updateDownloadExtras(vid, savedAnimatedPath, hasLyrics)
            }
            val updated = _downloads.value[vid]?.copy(
                status = DownloadStatus.COMPLETED,
                filePath = finalFile.absolutePath,
                coverPath = savedCoverPath,
                mimeType = info.mimeType,
                bitrate = info.bitrate,
                fileSizeBytes = sizeBytes.toULong(),
                downloadedAt = System.currentTimeMillis(),
                animatedCoverPath = savedAnimatedPath ?: _downloads.value[vid]?.animatedCoverPath,
                hasLyrics = hasLyrics || (_downloads.value[vid]?.hasLyrics == true)
            )
            if (updated != null) {
                updateLocalEntry(updated)
            }
            Log.d(
                TAG,
                "Downloaded $vid (${sizeBytes / 1024} KB, lyrics=$hasLyrics, anim=${savedAnimatedPath != null}, ${info.clientUsed})"
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { partFile.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            Log.w(TAG, "Download failed for $vid: ${e.message}")
            if (_downloads.value.containsKey(vid)) {
                runCatching {
                    engine.updateDownloadStatus(vid, DownloadStatus.FAILED, null, null, null, 0uL, 0uL)
                }
                _downloads.value[vid]?.let { cur ->
                    updateLocalEntry(cur.copy(status = DownloadStatus.FAILED))
                }
            }
        }
    }
}
