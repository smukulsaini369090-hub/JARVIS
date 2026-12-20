package com.maxai.jarvis.util

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.provider.Settings

data class ProcessExitNotice(
    val timestampMs: Long,
    val reason: Int,
    val isOemOrMemoryKill: Boolean,
    val message: String
)

object DiagnosticsEngine {

    const val ANDROID_10_EXIT_NOTICE =
        "Android 10 doesn't share why apps closed in the background. If 'Hey Max' stops overnight, check Battery settings."

    /**
     * Reads at most the 10 newest historical process exit records on Android 11+ (API 30+),
     * deduplicated against [lastSeenExitTimestampMs], without misattributing user stops,
     * app updates, crashes, or ANRs as OEM battery kills.
     */
    fun readLatestProcessExitNotice(
        context: Context,
        lastSeenExitTimestampMs: Long
    ): ProcessExitNotice? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return ProcessExitNotice(
                timestampMs = 0L,
                reason = -1,
                isOemOrMemoryKill = false,
                message = ANDROID_10_EXIT_NOTICE
            )
        }
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching null
            val exits = am.getHistoricalProcessExitReasons(context.packageName, 0, 10)
            val newest = exits.maxByOrNull { it.timestamp } ?: return@runCatching null
            if (newest.timestamp <= lastSeenExitTimestampMs) return@runCatching null
            val oemKill = OEMManager.isOemOrMemoryKillReason(newest.reason)
            val msg = when (newest.reason) {
                ApplicationExitInfo.REASON_LOW_MEMORY ->
                    "Android closed MAX AI earlier because device memory ran low."
                ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE ->
                    "System battery rules stopped MAX AI in the background. Review Autostart or Battery settings."
                ApplicationExitInfo.REASON_ANR ->
                    "MAX AI stopped responding earlier (ANR). Check diagnostics if this repeats."
                ApplicationExitInfo.REASON_CRASH,
                ApplicationExitInfo.REASON_CRASH_NATIVE ->
                    "MAX AI closed unexpectedly earlier. Check recent diagnostics before reporting."
                ApplicationExitInfo.REASON_PACKAGE_UPDATED,
                ApplicationExitInfo.REASON_USER_REQUESTED,
                ApplicationExitInfo.REASON_USER_STOPPED -> return@runCatching null
                else -> if (oemKill) {
                    "System froze MAX AI in the background. Review Battery settings if 'Hey Max' pauses."
                } else {
                    return@runCatching null
                }
            }
            ProcessExitNotice(
                timestampMs = newest.timestamp,
                reason = newest.reason,
                isOemOrMemoryKill = oemKill,
                message = msg
            )
        }.getOrNull()
    }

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
