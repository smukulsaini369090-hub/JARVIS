package com.maxai.jarvis.util

import android.content.Context
import timber.log.Timber
import java.io.File
import kotlin.system.measureTimeMillis

enum class StorageTier {
    EMMC, // Slower (Budget/Old)
    UFS   // Faster (Modern/Flagship)
}

/**
 * IoProfiler: Estimates storage performance via a startup benchmark.
 * Adjusts prefetching and caching strategies based on speed.
 */
object IoProfiler {

    private val benchmarkLock = Any()

    @Volatile
    private var cachedTier: StorageTier? = null

    fun isInitialized(): Boolean = cachedTier != null

    fun init(context: Context) {
        if (cachedTier != null) return
        synchronized(benchmarkLock) {
            if (cachedTier != null) return

            // Simple write/read benchmark to estimate latency
            val appContext = context.applicationContext ?: context
            val benchmarkFile = File(appContext.cacheDir, "io_benchmark.tmp")
            val data = ByteArray(1024 * 1024) { 0xFF.toByte() } // 1MB dummy data

            val time = measureTimeMillis {
                try {
                    benchmarkFile.writeBytes(data)
                    benchmarkFile.readBytes()
                    benchmarkFile.delete()
                } catch (e: Exception) {
                    Timber.e(e, "MAX AI: IO Benchmark failed")
                }
            }

            // Heuristic: If 1MB write+read takes > 150ms, it's likely a slow eMMC or throttled device.
            // UFS typically handles this in < 50ms.
            cachedTier = if (time > 150) StorageTier.EMMC else StorageTier.UFS

            Timber.i("MAX AI: IO Profiler Result: $cachedTier (Lat: ${time}ms)")
        }
    }

    fun getStorageTier(): StorageTier = cachedTier ?: StorageTier.EMMC

    /**
     * Recommended prefetch distance for lists.
     * Higher for slow storage to mask latency.
     */
    fun getRecommendedPrefetchDistance(): Int {
        return if (getStorageTier() == StorageTier.EMMC) 10 else 5
    }
}
