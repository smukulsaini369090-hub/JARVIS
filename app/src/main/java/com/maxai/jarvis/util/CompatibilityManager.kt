package com.maxai.jarvis.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.maxai.jarvis.util.GpuProfiler
import com.maxai.jarvis.util.GpuTier

enum class PerformanceTier {
    HIGH_END,   // Supports Glassmorphism, Complex Shaders, Blurs
    MID_RANGE,  // Supports Semi-transparency, standard M3 animations
    LOW_END     // Minimalist, solid colors, zero lag focus
}

data class FeatureStatus(
    val isEnabled: Boolean,
    val featureName: String,
    val reason: String
)

object CompatibilityManager {

    private val tierLock = Any()

    @Volatile
    private var cachedTier: PerformanceTier? = null

    fun getPerformanceTier(context: Context): PerformanceTier {
        cachedTier?.let { return it }
        val profilersReady = GpuProfiler.isInitialized() && IoProfiler.isInitialized()

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024 * 1024 * 1024)
        val memoryClass = activityManager.memoryClass

        // Non-blocking peek avoids stalling the Compose main thread on IO EGL initialization.
        val gpuTier = GpuProfiler.peekGpuTier()
            ?: if (totalRamGb >= 4 || memoryClass >= 128) GpuTier.HIGH else GpuTier.LOW
        val coreCount = CpuProfiler.getCoreCount()
        val storageTier = if (IoProfiler.isInitialized()) {
            IoProfiler.getStorageTier()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && totalRamGb >= 6) {
            StorageTier.UFS
        } else {
            StorageTier.EMMC
        }

        val tier = when {
            // High-End: Android 12+, 6GB+ RAM, High-End GPU, 8+ Cores AND UFS Storage
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                totalRamGb >= 6 &&
                gpuTier == GpuTier.HIGH &&
                coreCount >= 8 &&
                storageTier == StorageTier.UFS &&
                memoryClass >= 256 -> {
                PerformanceTier.HIGH_END
            }
            // Mid-Range: 4GB+ RAM OR High-End GPU OR 6+ Cores
            totalRamGb >= 4 || gpuTier == GpuTier.HIGH || coreCount >= 6 || memoryClass >= 128 -> {
                PerformanceTier.MID_RANGE
            }
            // Low-End: Default fallback for budget devices or eMMC storage
            else -> PerformanceTier.LOW_END
        }

        // Avoid permanently caching fallback readings until background GPU/IO profilers have finished.
        if (profilersReady) {
            synchronized(tierLock) {
                if (cachedTier == null) {
                    cachedTier = tier
                }
            }
        }
        return tier
    }

    fun isLlmSupported(context: Context): Boolean {
        // Basic check for local LLM support
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    }

    fun getCompatibilityReport(context: Context): String {
        val tier = getPerformanceTier(context)
        return when (tier) {
            PerformanceTier.HIGH_END -> "Fully Optimized"
            PerformanceTier.MID_RANGE -> "System Fully Compatible"
            PerformanceTier.LOW_END -> "Lite Mode Active (Legacy GPU)"
        }
    }

    fun getFeatureMatrix(context: Context): List<FeatureStatus> {
        val tier = getPerformanceTier(context)
        
        return listOf(
            FeatureStatus(
                isEnabled = isLlmSupported(context) && tier != PerformanceTier.LOW_END,
                featureName = "On-Device AI (Local Brain)",
                reason = if (tier == PerformanceTier.LOW_END) "Hardware limitations (Old GPU)" else "Supported"
            ),
            FeatureStatus(
                isEnabled = true,
                featureName = "Cloud AI (Gemini Flash)",
                reason = "AI Core Active"
            ),
            FeatureStatus(
                isEnabled = tier == PerformanceTier.HIGH_END,
                featureName = "Advanced Visual Effects",
                reason = if (tier == PerformanceTier.HIGH_END) "Enabled (High-End GPU)" else "Disabled for Performance"
            ),
            FeatureStatus(
                isEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                featureName = "Material You Dynamic UI",
                reason = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Active" else "Requires Android 12+"
            )
        )
    }
}
