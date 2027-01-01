package com.ytmusic.rust.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.ytmusic.rust.data.AppSettingsStore
import java.io.File

@OptIn(UnstableApi::class)
object AudioCacheManager {
    const val MAX_CACHE_BYTES = 150L * 1024L * 1024L // Default fallback 150 MB

    fun getConfiguredMaxCacheBytes(): Long {
        return AppSettingsStore.current.maxCacheMb.coerceIn(150, 2048).toLong() * 1024L * 1024L
    }

    @Volatile
    private var simpleCache: SimpleCache? = null

    fun getCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val appCtx = context.applicationContext
                // Asynchronously delete legacy audio_cache (old webm/opus spans)
                val legacyDir = File(appCtx.cacheDir, "audio_cache")
                if (legacyDir.exists()) {
                    Thread {
                        runCatching { legacyDir.deleteRecursively() }
                    }.start()
                }
                val cacheDir = File(appCtx.cacheDir, "audio_cache_v2")
                val evictor = LeastRecentlyUsedCacheEvictor(getConfiguredMaxCacheBytes())
                val dbProvider = StandaloneDatabaseProvider(appCtx)
                SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
            }
        }
    }

    fun cacheDataSourceFactory(context: Context): CacheDataSource.Factory {
        return CacheDataSource.Factory()
            .setCache(getCache(context))
            .setUpstreamDataSourceFactory(ChunkedYoutubeDataSource.Factory())
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun createDataSourceForDownloading(context: Context): CacheDataSource {
        return CacheDataSource.Factory()
            .setCache(getCache(context))
            .setUpstreamDataSourceFactory(ChunkedYoutubeDataSource.Factory())
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .createDataSourceForDownloading()
    }

    fun getCachedBytes(context: Context, videoId: String): Long {
        return runCatching {
            getCache(context).getCachedBytes(videoId, 0L, Long.MAX_VALUE)
        }.getOrDefault(0L)
    }

    fun getTotalCachedBytes(context: Context): Long {
        return runCatching {
            getCache(context).cacheSpace
        }.getOrDefault(0L)
    }

    fun clearAll(context: Context) {
        runCatching {
            val cache = getCache(context)
            val keys = cache.keys.toList()
            for (k in keys) {
                runCatching { cache.removeResource(k) }
            }
        }
    }
}
