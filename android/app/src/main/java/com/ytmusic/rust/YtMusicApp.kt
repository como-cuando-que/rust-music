package com.ytmusic.rust

import android.app.Application
import android.graphics.Bitmap
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.ytmusic.rust.data.AppSettingsStore
import com.ytmusic.rust.data.AppUpdater
import com.ytmusic.rust.data.NetworkMonitor
import uniffi.ytmusic_core.YtMusicEngine
import java.io.File
import java.util.Locale

class YtMusicApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppSettingsStore.init(this)
        AppUpdater.hydrateFromCache()
        NetworkMonitor.init(this)
        val dbFile = File(filesDir, "ytmusic_local.db")
        val lang = Locale.getDefault().language.ifBlank { "es" }
        val country = Locale.getDefault().country.ifBlank { "US" }
        engine = YtMusicEngine(dbFile.absolutePath, lang, country)
    }

    override fun newImageLoader(): ImageLoader {
        val lowRam = com.ytmusic.rust.data.DevicePerformance.isLowRamHardware(this)
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (lowRam) 0.15 else 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .respectCacheHeaders(false)
            .build()
    }

    companion object {
        lateinit var instance: YtMusicApp
            private set

        lateinit var engine: YtMusicEngine
            private set
    }
}
