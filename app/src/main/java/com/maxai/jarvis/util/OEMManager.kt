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
     * Pure brand-to-component mapping for autostart / battery management screens across major OEMs.
     */
    internal fun buildAutostartComponentCandidates(manufacturer: String): List<Pair<String, String>> {
        val brand = manufacturer.lowercase()
        return when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> listOf(
                "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
            brand.contains("oneplus") || brand.contains("oppo") || brand.contains("realme") -> listOf(
                "com.oplus.safecenter" to "com.oplus.safecenter.startupapp.StartupAppListActivity",
                "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
                "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
                "com.oneplus.security" to "com.oneplus.security.chainlaunch.free.ChainLaunchLineActivity"
            )
            brand.contains("vivo") || brand.contains("iqoo") -> listOf(
                "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"
            )
            brand.contains("samsung") -> listOf(
                "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
                "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity"
            )
            brand.contains("huawei") || brand.contains("honor") -> listOf(
                "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity"
            )
            brand.contains("infinix") || brand.contains("tecno") -> listOf(
                "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity"
            )
            brand.contains("asus") -> listOf(
                "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity"
            )
            else -> emptyList()
        }
    }

    /**
     * Attempts to open the brand-specific "Autostart" or "Background Management" settings,
     * falling back safely to Android battery settings and ACTION_APPLICATION_DETAILS_SETTINGS.
     */
    fun openAutostartSettings(context: Context): Boolean {
        val launched = runCatching {
            val brand = Build.MANUFACTURER.orEmpty().lowercase()
            val intents = mutableListOf<Intent>()
            for ((pkg, cls) in buildAutostartComponentCandidates(brand)) {
                intents.add(Intent().setComponent(ComponentName(pkg, cls)))
            }
            if (brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")) {
                intents.add(Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT))
            }
            intents.add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            intents.add(RestrictedSettingsHelper.buildAppDetailsIntent(context.packageName))

            for (intent in intents) {
                val ok = runCatching {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    Timber.d("Successfully launched OEM intent: ${intent.component ?: intent.action}")
                    true
                }.onFailure { err ->
                    Timber.w(err, "Failed to launch OEM intent: ${intent.component ?: intent.action}")
                }.getOrDefault(false)
                if (ok) return@runCatching true
            }
            false
        }.onFailure { err ->
            Timber.w(err, "OEM autostart lookup failed; falling back to App Info")
        }.getOrDefault(false)

        return if (launched) {
            true
        } else {
            RestrictedSettingsHelper.openAppDetailsSettings(context)
        }
    }

    fun getOptimizationGuidance(): String {
        val brand = Build.MANUFACTURER.orEmpty().lowercase()
        return when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") ->
                "Go to Settings > Apps > Permissions > Autostart and enable MAX AI."
            brand.contains("samsung") ->
                "Go to Settings > Battery > Background usage limits > Never sleeping apps and add MAX AI."
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") ->
                "Go to App Info > Battery usage > Allow background activity and Auto-launch."
            brand.contains("vivo") || brand.contains("iqoo") ->
                "Go to iManager > App Manager > Autostart manager and enable MAX AI, plus set Battery to High background power usage."
            else -> "Disable Battery Optimization for MAX AI in system settings if background listening stops."
        }
    }

    /**
     * Detects heavy OEM skins that aggressively stop background wake-word services.
     */
    fun isHeavySkin(manufacturer: String = Build.MANUFACTURER.orEmpty()): Boolean {
        val brand = manufacturer.lowercase()
        return brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") ||
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") ||
            brand.contains("vivo") || brand.contains("iqoo") || brand.contains("samsung")
    }

    /**
     * Returns true strictly for OS/OEM memory or freezer kills (never user stops, updates, crashes, or ANRs).
     */
    fun isOemOrMemoryKillReason(reason: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return reason == android.app.ApplicationExitInfo.REASON_LOW_MEMORY ||
            reason == android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                reason == android.app.ApplicationExitInfo.REASON_FREEZER)
    }

    /**
     * Previously added a 50ms delay on heavy OEM skins; Compose RenderThread dispatches
     * touch feedback immediately, so zero artificial tap lag keeps interactions crisp.
     */
    fun getInteractionDelayMs(): Long = 0L
}
