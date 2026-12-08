package com.maxai.jarvis.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import timber.log.Timber

enum class InstallSourceKind {
    PLAY_STORE,
    SIDELOAD_OR_PACKAGE_INSTALLER,
    UNKNOWN
}

/**
 * Helpers for Android 13+ sideloaded Restricted Settings detection/recovery
 * and crash-safe external Intent launching with Android 11+ <queries> visibility.
 */
object RestrictedSettingsHelper {

    private const val PLAY_STORE_PACKAGE = "com.android.vending"

    fun detectInstallSource(context: Context): InstallSourceKind {
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()

        return when {
            installer == PLAY_STORE_PACKAGE -> InstallSourceKind.PLAY_STORE
            installer != null -> InstallSourceKind.SIDELOAD_OR_PACKAGE_INSTALLER
            else -> InstallSourceKind.SIDELOAD_OR_PACKAGE_INSTALLER
        }
    }

    /**
     * Returns true when the device runs Android 13+ (API 33+) and the app is not a Play-installed
     * channel (so "Allow restricted settings" in App Info may be needed for Accessibility / Notification access).
     */
    fun shouldShowRestrictedSettingsHelp(
        sdkInt: Int = Build.VERSION.SDK_INT,
        supportsDirectRestrictedSettingsGuide: Boolean = true,
        installSourceKind: InstallSourceKind = InstallSourceKind.SIDELOAD_OR_PACKAGE_INSTALLER,
        isAccessibilityEnabled: Boolean = false,
        hasNotificationAccess: Boolean = false
    ): Boolean {
        if (!supportsDirectRestrictedSettingsGuide) return false
        if (sdkInt < Build.VERSION_CODES.TIRAMISU) return false
        if (installSourceKind == InstallSourceKind.PLAY_STORE) return false
        return !isAccessibilityEnabled || !hasNotificationAccess
    }

    fun buildAppDetailsIntent(packageName: String): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openAppDetailsSettings(context: Context): Boolean {
        return runCatching {
            val intent = buildAppDetailsIntent(context.packageName)
            safeStartActivity(
                context = context,
                intent = intent,
                label = "App Info settings"
            )
        }.onFailure { err ->
            Timber.w(err, "Unable to construct App Info settings intent")
        }.getOrDefault(false)
    }

    fun safeStartActivity(
        context: Context,
        intent: Intent,
        label: String = intent.action ?: "external action"
    ): Boolean {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.onFailure { err ->
            when (err) {
                is ActivityNotFoundException -> Timber.w("No activity available for %s", label)
                is SecurityException -> Timber.w(err, "Permission denied launching %s", label)
                else -> Timber.w(err, "Failed to launch %s", label)
            }
        }.getOrDefault(false)
    }
}
