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
            val data = ByteArray(128 * 1024) { 0xFF.toByte() } // 128KB probe avoids startup GC spikes

            val time = measureTimeMillis {
                try {
                    benchmarkFile.writeBytes(data)
                    benchmarkFile.readBytes()
                } catch (e: Exception) {
                    Timber.e(e, "MAX AI: IO Benchmark failed")
                } finally {
                    runCatching { benchmarkFile.delete() }
                }
            }

            // Heuristic: If 128KB write+read takes > 60ms, it's likely a slow eMMC or throttled device.
            cachedTier = if (time > 60) StorageTier.EMMC else StorageTier.UFS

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
