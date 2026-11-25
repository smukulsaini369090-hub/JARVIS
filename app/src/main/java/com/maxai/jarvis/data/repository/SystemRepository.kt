package com.maxai.jarvis.data.repository

import android.content.Context
import android.provider.Settings
import android.media.AudioManager
import com.maxai.jarvis.util.SystemToggleManager
import com.maxai.jarvis.util.MaxAiSystemMonitor
import com.maxai.jarvis.util.ServiceUtils
import com.maxai.jarvis.util.OEMManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SystemRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val systemMonitor: MaxAiSystemMonitor,
    private val accessibilityRepository: com.maxai.jarvis.data.repository.AccessibilityRepository
) {
    fun isAccessibilityEnabled(): Boolean = ServiceUtils.isAccessibilityServiceEnabled(context)
    
    fun hasNotificationAccess(): Boolean = ServiceUtils.isNotificationServiceEnabled(context)
    
    fun hasMicrophonePermission(): Boolean = ServiceUtils.hasRecordAudioPermission(context)
    
    fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(context)
    
    fun hasWriteSettingsPermission(): Boolean = Settings.System.canWrite(context)
    
    fun isIgnoringBatteryOptimizations(): Boolean = OEMManager.isIgnoringBatteryOptimizations(context)

    fun toggleFlashlight(enabled: Boolean) {
        SystemToggleManager.toggleFlashlight(context, enabled)
    }

    fun toggleBluetooth(enabled: Boolean) {
        SystemToggleManager.toggleBluetooth(context, enabled)
    }

    fun setVolume(percentage: Int) {
        SystemToggleManager.setVolumePercentage(context, percentage)
    }

    fun setBrightness(level: Int) {
        SystemToggleManager.setBrightness(context, level)
    }

    fun openLocationSettings() = SystemToggleManager.openLocationSettings(context)
    fun openMobileDataSettings() = SystemToggleManager.openMobileDataSettings(context)
    fun openAirplaneModeSettings() = SystemToggleManager.openAirplaneModeSettings(context)
    fun openWifiSettings() = SystemToggleManager.openWifiSettings(context)
    fun openHotspotSettings() = SystemToggleManager.openHotspotSettings(context)

    fun getBatteryStatus(): String {
        val level = systemMonitor.getBatteryLevel()
        val charging = if (systemMonitor.isCharging()) "currently charging" else "not charging"
        return "Battery is at $level percent and it is $charging."
    }

    fun getFullReport(): String {
        return systemMonitor.getFullReport()
    }

    fun isMusicActive(): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audioManager.isMusicActive
    }

    fun isMediaAppForeground(): Boolean {
        val pkg = accessibilityRepository.getCurrentPackageName()?.lowercase() ?: ""
        val mediaPackages = setOf(
            "com.google.android.youtube", 
            "com.spotify.music", 
            "com.apple.android.music",
            "com.amazon.mp3",
            "com.jio.media.jiobeats",
            "com.gaana",
            "com.netflix.mediaclient",
            "com.disney.plus"
        )
        return mediaPackages.any { pkg.contains(it) }
    }
}
