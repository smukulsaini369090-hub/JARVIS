package com.maxai.jarvis.util

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import timber.log.Timber
import java.util.concurrent.Executors

/**
 * CpuProfiler: Detects CPU capabilities and provides optimized execution strategies.
 * Prevents main thread jank by offloading work based on core count.
 */
object CpuProfiler {

    private val coreCount = Runtime.getRuntime().availableProcessors()
    
    /**
     * Optimized Dispatcher for background work.
     * On devices with fewer cores (<= 4), we limit background threads to keep the UI responsive.
     */
    val backgroundDispatcher: CoroutineDispatcher = if (coreCount <= 4) {
        // Reserve cores for UI, limit background to 2
        Executors.newFixedThreadPool(2).asCoroutineDispatcher()
    } else {
        // High-end device, use standard IO dispatcher (scaled to cores)
        Dispatchers.IO
    }

    fun init() {
        Timber.i("MAX AI: CPU Profiler Initialized. Detected $coreCount cores.")
        if (coreCount <= 4) {
            Timber.w("MAX AI: Low core count detected. Background concurrency restricted to preserve UI fluidness.")
        }
    }

    fun getCoreCount(): Int = coreCount

    /**
     * Determines if heavy data parsing should be done with extra caution.
     */
    fun isLowPerformanceCpu(): Boolean = coreCount <= 4
}
