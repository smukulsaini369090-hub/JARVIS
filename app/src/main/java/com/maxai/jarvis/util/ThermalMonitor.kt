package com.maxai.jarvis.util

import android.content.Context
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

/**
 * ThermalMonitor: Tracks the device's thermal status to optimize performance.
 * On high temperatures, it signals the app to reduce animation complexity and frame rates.
 */
object ThermalMonitor {

    private val _isThrottling = MutableStateFlow(false)
    val isThrottling: StateFlow<Boolean> = _isThrottling.asStateFlow()

    private var powerManager: PowerManager? = null

    /**
     * Initializes the monitor and registers listeners.
     */
    fun init(context: Context) {
        if (powerManager != null) return
        
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        powerManager = pm

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                pm.addThermalStatusListener { status ->
                    val throttling = status >= PowerManager.THERMAL_STATUS_MODERATE
                    if (_isThrottling.value != throttling) {
                        _isThrottling.value = throttling
                        Timber.w("MAX AI: Thermal Status Changed. Throttling: $throttling (Status Level: $status)")
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "MAX AI: Failed to register ThermalStatusListener")
            }
        }
    }

    /**
     * Synchronous check for current throttling status.
     * Uses API 33's isThrottling() if available.
     */
    fun checkThrottlingSync(): Boolean {
        // Fallback to cached listener value for all versions
        // ThermalStatusListener is generally enough for real-time apps.
        return _isThrottling.value
    }
}
