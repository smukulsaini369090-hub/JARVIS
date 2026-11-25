package com.maxai.jarvis.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import timber.log.Timber
import androidx.core.net.toUri

object OEMManager {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun requestIgnoreBatteryOptimizations(context: Context) {
        try {
            // Use general settings by default to comply with Play Store policies
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Timber.e(e, "Failed to open battery optimization settings")
        }
    }

    fun getDeviceBrand(): String {
        return Build.MANUFACTURER.lowercase().replaceFirstChar { it.uppercase() }
    }

    /**
     * Attempts to open the brand-specific "Autostart" or "Background Management" settings.
     */
    fun openAutostartSettings(context: Context): Boolean {
        val brand = Build.MANUFACTURER.lowercase()
        val intents = mutableListOf<Intent>()

        when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> {
                intents.add(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
                intents.add(Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT))
            }
            brand.contains("oppo") || brand.contains("realme") -> {
                intents.add(Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")))
                intents.add(Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")))
                intents.add(Intent().setComponent(ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")))
            }
            brand.contains("vivo") || brand.contains("iqoo") -> {
                intents.add(Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")))
                intents.add(Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")))
            }
            brand.contains("oneplus") || brand.contains("oppo") || brand.contains("realme") -> {
                intents.add(Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")))
                intents.add(Intent().setComponent(ComponentName("com.oneplus.security", "com.oneplus.security.chainlaunch.free.ChainLaunchLineActivity")))
            }
            brand.contains("motorola") || brand.contains("lenovo") -> {
                intents.add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            brand.contains("samsung") -> {
                // Samsung uses background limits instead of explicit autostart
                intents.add(Intent().setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")))
                intents.add(Intent().setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity")))
            }
            brand.contains("huawei") || brand.contains("honor") -> {
                intents.add(Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")))
            }
            brand.contains("infinix") || brand.contains("tecno") -> {
                intents.add(Intent().setComponent(ComponentName("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity")))
            }
            brand.contains("asus") -> {
                intents.add(Intent().setComponent(ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity")))
            }
        }

        // Add standard fallback for all brands
        intents.add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        intents.add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = "package:${context.packageName}".toUri()
        })

        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                Timber.d("Successfully launched OEM intent: ${intent.component ?: intent.action}")
                return true
            } catch (e: Exception) {
                Timber.w("Failed to launch OEM intent: ${intent.component ?: intent.action}")
            }
        }
        return false
    }

    fun getOptimizationGuidance(): String {
        val brand = Build.MANUFACTURER.lowercase()
        return when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> 
                "Go to Settings > Apps > Permissions > Autostart and enable MAX AI."
            brand.contains("samsung") -> 
                "Go to Settings > Battery > Background usage limits > Never sleeping apps and add MAX AI."
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") -> 
                "Go to App Info > Battery usage > Allow background activity and Auto-launch."
            else -> "Disable Battery Optimization for MAX AI in system settings for best performance."
        }
    }

    /**
     * Detects if the device uses a heavy OEM skin that might require animation adjustments.
     */
    fun isHeavySkin(): Boolean {
        val brand = Build.MANUFACTURER.lowercase()
        return brand.contains("xiaomi") || brand.contains("oppo") || 
               brand.contains("vivo") || brand.contains("samsung") || 
               brand.contains("realme")
    }

    /**
     * Returns a recommended delay for UI interactions on laggy OEM skins to ensure
     * touch feedback is properly registered before window composition happens.
     */
    fun getInteractionDelayMs(): Long {
        return if (isHeavySkin()) 50L else 0L
    }
}
