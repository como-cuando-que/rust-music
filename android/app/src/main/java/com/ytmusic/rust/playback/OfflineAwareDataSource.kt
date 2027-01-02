package com.ytmusic.rust.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.TransferListener

/**
 * Wraps the streaming `CacheDataSource` so any track permanently downloaded under
 * `filesDir/downloads/` plays directly from local storage with zero network usage
 * and zero duplication inside ExoPlayer's LRU cache.
 */
@OptIn(UnstableApi::class)
class OfflineAwareDataSource(
    private val onlineFactory: DataSource.Factory
) : DataSource {

    class Factory(private val onlineFactory: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = OfflineAwareDataSource(onlineFactory)
    }

    private val transferListeners = mutableListOf<TransferListener>()
    private var activeDelegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners.add(transferListener)
        activeDelegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        if (uri.scheme == PlaybackService.SCHEME_YTMUSIC) {
            val vid = uri.host ?: uri.path?.trimStart('/')
            if (!vid.isNullOrBlank()) {
                val local = TrackDownloadManager.getCompletedAudioFile(vid)
                if (local != null) {
                    val (file, record) = local
                    ChunkedYoutubeDataSource.publishOfflineQuality(vid, record.mimeType, record.bitrate)
                    val fileDs = FileDataSource()
                    transferListeners.forEach(fileDs::addTransferListener)
                    activeDelegate = fileDs
                    val localSpec = dataSpec.buildUpon()
                        .setUri(Uri.fromFile(file))
                        .setKey(null)
                        .build()
                    return fileDs.open(localSpec)
                }
            }
        }
        val online = onlineFactory.createDataSource()
        transferListeners.forEach(online::addTransferListener)
        activeDelegate = online
        return online.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return activeDelegate?.read(buffer, offset, length) ?: -1
    }

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun close() {
        try {
            activeDelegate?.close()
        } finally {
            activeDelegate = null
        }
    }
}
