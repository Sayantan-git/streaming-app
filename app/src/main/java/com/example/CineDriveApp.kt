package com.example

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.drive.DriveRepository
import okhttp3.OkHttpClient
import java.io.File

@OptIn(UnstableApi::class)
class CineDriveApp : Application(), ImageLoaderFactory {
    val sharedOkHttpClient: OkHttpClient by lazy {
        DriveRepository.createBearerOkHttpClient()
    }

    val mediaCache: SimpleCache by lazy {
        val cacheDir = File(cacheDir, "cinedrive_stream_cache")
        val evictor = LeastRecentlyUsedCacheEvictor(250L * 1024L * 1024L) // 250 MB LRU buffer cache
        val databaseProvider = StandaloneDatabaseProvider(this)
        SimpleCache(cacheDir, evictor, databaseProvider)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(sharedOkHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "cinedrive_image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(150)
            .build()
    }
}
