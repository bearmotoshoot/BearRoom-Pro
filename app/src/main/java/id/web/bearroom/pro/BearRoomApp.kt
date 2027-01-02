package id.web.bearroom.pro

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import id.web.bearroom.pro.engine.CrashRecoveryHandler

class BearRoomApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        id.web.bearroom.pro.engine.CrashLog.init(this)
        CrashRecoveryHandler.install(this)
    }

    override fun newImageLoader(): ImageLoader {
        // Konfigurasi Coil hemat memori untuk sesi 1.500–5.000+ foto tanpa OOM
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.14)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("filmstrip_cache"))
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            .allowRgb565(true) // Hemat 50% RAM thumbnail di grid ribuan foto
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) {
            Coil.imageLoader(this).memoryCache?.clear()
        }
    }
}
