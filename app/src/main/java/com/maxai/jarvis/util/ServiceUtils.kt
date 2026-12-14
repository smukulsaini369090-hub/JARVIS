package com.maxai.jarvis.util

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityManager
import com.maxai.jarvis.MaxAiAccessibilityService

object ServiceUtils {
    const val INTERNAL_COMMAND_PERMISSION =
        "${com.maxai.jarvis.BuildConfig.APPLICATION_ID}.permission.INTERNAL_COMMAND"

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        for (enabledService in enabledServices) {
            val enabledServiceInfo = enabledService.resolveInfo.serviceInfo
            if ((enabledServiceInfo.packageName == context.packageName) && 
                (enabledServiceInfo.name == MaxAiAccessibilityService::class.java.name)) {
                return true
            }
        }
        return false
    }

    fun hasRecordAudioPermission(context: Context): Boolean {
        return context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    fun isNotificationServiceEnabled(context: Context): Boolean {
        val packageNames = android.provider.Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        )
        return packageNames?.contains(context.packageName) == true
    }

    fun isServiceRunning(context: Context, serviceClass: Class<*>): Boolean {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        @Suppress("DEPRECATION")
        for (service in manager.getRunningServices(Int.MAX_VALUE)) {
            if (serviceClass.name == service.service.className) {
                return true
            }
        }
        return false
    }

    /**
     * Sends a signal to check if the services are responsive.
     */
    fun verifySystemLiveliness(context: Context) {
        val intent = Intent("com.maxai.jarvis.HEARTBEAT")
        intent.setPackage(context.packageName)
        context.sendBroadcast(intent, INTERNAL_COMMAND_PERMISSION)
    }
}
