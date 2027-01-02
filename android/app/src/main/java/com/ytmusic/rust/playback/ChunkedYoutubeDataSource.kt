package com.ytmusic.rust.playback

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.ytmusic.rust.YtMusicApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import uniffi.ytmusic_core.StreamInfo
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Custom Media3 DataSource backed by a shared pooled OkHttpClient (HTTP/2 + keep-alive)
 * that fetches YouTube Music audio streams in bounded 512 KB chunks.
 *
 * Avoids opening a new TLS connection per chunk/seek and avoids YouTube's HTTP 403 on
 * open-ended `Range: bytes=0-` requests. On HTTP 403, tries ANDROID_VR fallback once
 * and then fails fast after invalidating the cached URL to prevent silent retry loops.
 */
@OptIn(UnstableApi::class)
class ChunkedYoutubeDataSource : BaseDataSource(/* isNetwork = */ true) {

    class Factory : DataSource.Factory {
        override fun createDataSource(): DataSource = ChunkedYoutubeDataSource()
    }

    private var opened = false
    private var isDelegatePlain = false
    private var plainDelegate: OkHttpDataSource? = null

    private var activeUri: Uri? = null
    private var videoId: String? = null
    private var streamInfo: StreamInfo? = null
    private var currentPosition: Long = 0L
    private var totalLength: Long = C.LENGTH_UNSET.toLong()
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()

    private var chunkUpstream: OkHttpDataSource? = null
    private var chunkBytesRemaining: Long = 0L
    private var activeChunkSize: Long = DEFAULT_CHUNK_SIZE
    private var triedFallback = false

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        activeUri = uri
        transferInitializing(dataSpec)

        if (uri.scheme != PlaybackService.SCHEME_YTMUSIC) {
            isDelegatePlain = true
            val delegate = OkHttpDataSource.Factory(sharedHttpClient).createDataSource()
            plainDelegate = delegate
            val len = delegate.open(dataSpec)
            opened = true
            transferStarted(dataSpec)
            return len
        }

        val vid = uri.host ?: uri.path?.trimStart('/')
            ?: throw IOException("Missing videoId in ytmusic URI: $uri")
        videoId = vid

        val info = try {
            YtMusicApp.engine.getStreamInfo(vid)
        } catch (e: Exception) {
            throw IOException("Failed to resolve stream for $vid: ${e.message}", e)
        }

        streamInfo = info
        publishQuality(vid, info)
        activeUri = Uri.parse(info.url)
        currentPosition = dataSpec.position
        totalLength = info.contentLength?.toLong() ?: C.LENGTH_UNSET.toLong()
        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            totalLength != C.LENGTH_UNSET.toLong() -> (totalLength - currentPosition).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }
        activeChunkSize = DEFAULT_CHUNK_SIZE
        triedFallback = false

        Log.d(
            TAG,
            "Opening $vid via ${info.clientUsed} (${info.mimeType}, totalLength=$totalLength, pos=$currentPosition)"
        )

        openNextChunk()

        if (bytesRemaining == C.LENGTH_UNSET.toLong() && totalLength != C.LENGTH_UNSET.toLong()) {
            bytesRemaining = (totalLength - currentPosition).coerceAtLeast(0L)
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (isDelegatePlain) {
            val read = plainDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
            if (read > 0) bytesTransferred(read)
            return read
        }
        if (bytesRemaining == 0L) {
            return C.RESULT_END_OF_INPUT
        }

        val toRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            minOf(length.toLong(), bytesRemaining).toInt()
        } else {
            length
        }

        while (true) {
            val up = chunkUpstream
            if (up != null && chunkBytesRemaining > 0L) {
                val readLen = minOf(toRead.toLong(), chunkBytesRemaining).toInt()
                val read = up.read(buffer, offset, readLen)
                if (read > 0) {
                    chunkBytesRemaining -= read
                    currentPosition += read
                    if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                        bytesRemaining -= read
                    }
                    bytesTransferred(read)
                    return read
                }
            }
            closeChunkUpstream()
            if (hasMoreBytesToFetch()) {
                openNextChunk()
                continue
            }
            return C.RESULT_END_OF_INPUT
        }
    }

    private fun hasMoreBytesToFetch(): Boolean {
        if (bytesRemaining == 0L) return false
        if (totalLength != C.LENGTH_UNSET.toLong() && currentPosition >= totalLength) return false
        return true
    }

    private fun nextChunkLength(): Long {
        val byTotal = if (totalLength != C.LENGTH_UNSET.toLong()) {
            (totalLength - currentPosition).coerceAtLeast(0L)
        } else {
            activeChunkSize
        }
        val byRemaining = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining.coerceAtLeast(0L)
        } else {
            activeChunkSize
        }
        return minOf(activeChunkSize, byTotal, byRemaining)
    }

    private fun openNextChunk() {
        val vid = videoId ?: throw IOException("Missing videoId")

        while (true) {
            val info = streamInfo ?: throw IOException("No streamInfo available")
            val chunkLen = nextChunkLength()
            if (chunkLen <= 0L) {
                chunkBytesRemaining = 0L
                return
            }
            val endInclusive = currentPosition + chunkLen - 1L
            closeChunkUpstream()
            val upstream = OkHttpDataSource.Factory(sharedHttpClient)
                .setUserAgent(info.userAgent)
                .createDataSource()

            val spec = DataSpec.Builder()
                .setUri(Uri.parse(info.url))
                .setPosition(currentPosition)
                .setLength(chunkLen)
                .build()

            try {
                val openedLen = upstream.open(spec)
                if (totalLength == C.LENGTH_UNSET.toLong()) {
                    extractTotalLengthFromHeaders(upstream.responseHeaders)?.let { total ->
                        totalLength = total
                    }
                }
                chunkUpstream = upstream
                chunkBytesRemaining = if (openedLen != C.LENGTH_UNSET.toLong()) openedLen else chunkLen
                return
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                upstream.closeQuietly()
                if (e.responseCode == 403 && activeChunkSize > FALLBACK_CHUNK_SIZE) {
                    Log.w(
                        TAG,
                        "Got 403 on $vid 2MB chunk $currentPosition-$endInclusive; stepping down to 512KB"
                    )
                    activeChunkSize = FALLBACK_CHUNK_SIZE
                    continue
                }
                if (e.responseCode == 403 && !triedFallback) {
                    triedFallback = true
                    Log.w(
                        TAG,
                        "OkHttpDataSource got 403 on $vid range $currentPosition-$endInclusive; trying fallback client once"
                    )
                    val fbInfo = try {
                        YtMusicApp.engine.getStreamInfoFallback(vid)
                    } catch (fbErr: Exception) {
                        YtMusicApp.engine.invalidateStreamCache(vid)
                        throw e
                    }
                    streamInfo = fbInfo
                    publishQuality(vid, fbInfo)
                    activeUri = Uri.parse(fbInfo.url)
                    fbInfo.contentLength?.toLong()?.let { totalLength = it }
                    continue
                }
                if (e.responseCode == 403) {
                    YtMusicApp.engine.invalidateStreamCache(vid)
                }
                throw e
            }
        }
    }

    private fun extractTotalLengthFromHeaders(headers: Map<String, List<String>>): Long? {
        val contentRange = headers.entries
            .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?.value
            ?.firstOrNull()
            ?: return null
        val slashIdx = contentRange.lastIndexOf('/')
        if (slashIdx < 0 || slashIdx == contentRange.lastIndex) return null
        return contentRange.substring(slashIdx + 1).trim().toLongOrNull()
    }

    private fun closeChunkUpstream() {
        chunkUpstream?.closeQuietly()
        chunkUpstream = null
        chunkBytesRemaining = 0L
    }

    private fun DataSource.closeQuietly() {
        try {
            close()
        } catch (_: Exception) {
        }
    }

    override fun getUri(): Uri? = activeUri

    override fun close() {
        if (isDelegatePlain) {
            plainDelegate?.closeQuietly()
            plainDelegate = null
            isDelegatePlain = false
        } else {
            closeChunkUpstream()
        }
        activeUri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    companion object {
        private const val TAG = "YtMusicPlayback"
        private const val DEFAULT_CHUNK_SIZE = 2L * 1024L * 1024L // 2 MB
        private const val FALLBACK_CHUNK_SIZE = 512L * 1024L // 512 KB

        private val _lastStreamQuality = MutableStateFlow<Pair<String, String>?>(null)
        val lastStreamQuality: StateFlow<Pair<String, String>?> = _lastStreamQuality.asStateFlow()

        private fun publishQuality(videoId: String, info: StreamInfo) {
            val mime = info.mimeType.lowercase()
            val codec = when {
                mime.contains("opus") -> "OPUS"
                mime.contains("mp4a") || mime.contains("mp4") || mime.contains("aac") -> "AAC"
                mime.contains("webm") -> "WEBM"
                else -> "AUDIO"
            }
            val kbps = (info.bitrate.toLong() / 1000L).coerceAtLeast(0L)
            val label = if (kbps > 0L) "$codec • $kbps kbps" else codec
            _lastStreamQuality.value = videoId to label
        }

        fun publishOfflineQuality(videoId: String, mimeType: String?, bitrate: ULong) {
            val mime = mimeType.orEmpty().lowercase()
            val codec = when {
                mime.contains("opus") -> "OPUS"
                mime.contains("mp4a") || mime.contains("mp4") || mime.contains("aac") -> "AAC"
                mime.contains("webm") -> "WEBM"
                else -> "AUDIO"
            }
            val kbps = (bitrate.toLong() / 1000L).coerceAtLeast(0L)
            val label = if (kbps > 0L) "OFFLINE • $codec • $kbps kbps" else "OFFLINE • $codec"
            _lastStreamQuality.value = videoId to label
        }

        private val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }
    }
}
