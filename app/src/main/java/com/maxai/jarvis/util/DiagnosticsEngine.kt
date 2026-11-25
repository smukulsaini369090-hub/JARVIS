package com.maxai.jarvis.util

import android.content.Context
import android.provider.Settings

object DiagnosticsEngine {

    fun runFullCheckup(context: Context): String {
        val monitor = MaxAiSystemMonitor(context)
        val report = StringBuilder("Sir, let me check my systems. ")

        // 1. Accessibility Service
        val a11yActive = ServiceUtils.isAccessibilityServiceEnabled(context)
        if (!a11yActive) {
            report.append("My accessibility service is disabled, so I cannot control your screen. ")
        }

        // 2. Notification Access
        val notificationActive = ServiceUtils.isNotificationServiceEnabled(context)
        if (!notificationActive) {
            report.append("Notification access is missing, I won't be able to read your messages. ")
        }

        // 3. Microphone Permission
        val micPermission = ServiceUtils.hasRecordAudioPermission(context)
        if (!micPermission) {
            report.append("I don't have microphone permission. Please enable it. ")
        }

        // 4. Battery Optimization
        val isOptimizing = !OEMManager.isIgnoringBatteryOptimizations(context)
        if (isOptimizing) {
            report.append("Battery optimization is active, system might kill me in the background. ")
        }

        // 5. Hindi Voice Data
        report.append("If I sound robotic, please check if the Hindi voice pack is downloaded in my settings. ")

        // 6. Overlay Permission
        val hasOverlay = Settings.canDrawOverlays(context)
        if (!hasOverlay) {
            report.append("I don't have permission to show my status on top of other apps. ")
        }

        // Final Summary
        if (a11yActive && notificationActive && micPermission && !isOptimizing) {
            report.append("Everything looks perfect. My battery is at ${monitor.getBatteryLevel()} percent and I am ready for your commands.")
        } else {
            report.append("Other than these issues, my battery is at ${monitor.getBatteryLevel()} percent and I am standing by.")
        }

        return report.toString()
    }
}
