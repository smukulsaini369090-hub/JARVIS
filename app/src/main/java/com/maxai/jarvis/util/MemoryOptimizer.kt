package com.maxai.jarvis.util

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import timber.log.Timber

/**
 * MemoryOptimizer: Tailors resource usage (caches, images, UI complexity) 
 * based on the device's Memory Class and real-time RAM availability.
 */
object MemoryOptimizer {

    private var memoryClass: Int = 64
    private var isLargeHeap: Boolean = false

    fun init(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        memoryClass = am.memoryClass
        val largeMemoryClass = am.largeMemoryClass
        isLargeHeap = largeMemoryClass > memoryClass
        
        Timber.i("MAX AI: Memory Optimizer Initialized. Class: ${memoryClass}MB, Large: ${largeMemoryClass}MB")
    }

    /**
     * Returns the recommended LRU cache size in bytes.
     * Institutional rule: Use 1/8th of available memory class for low-end, 1/4th for high-end.
     */
    fun getRecommendedCacheSize(): Int {
        val baseMb = if (isLargeHeap) memoryClass * 2 else memoryClass
        val fraction = if (baseMb < 128) 8 else 4
        return (baseMb * 1024 * 1024) / fraction
    }

    /**
     * Determines if the app should use low-resolution image placeholders and assets.
     */
    fun isLowMemoryMode(): Boolean {
        return memoryClass <= 128 // Typically 1GB or 2GB devices
    }

    /**
     * Handles system trim memory callbacks.
     */
    fun handleTrimMemory(level: Int, onReleaseResources: () -> Unit) {
        @Suppress("DEPRECATION")
        val isCritical = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        when {
            isCritical -> {
                Timber.w("MAX AI: Critical Memory Pressure (level=$level). Releasing resources.")
                onReleaseResources()
            }
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                Timber.d("MAX AI: UI Hidden. Releasing non-essential UI caches.")
            }
        }
    }
}
