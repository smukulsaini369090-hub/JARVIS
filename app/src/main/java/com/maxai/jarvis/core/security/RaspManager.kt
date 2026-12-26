package com.maxai.jarvis.core.security

import android.content.Context
import android.os.Build
import com.maxai.jarvis.BuildConfig
import java.io.File

/**
 * Runtime Application Self-Protection (RASP) Manager.
 * Detects Root, Emulators, Debuggers, and Hooking frameworks (Frida).
 * 
 * DESIGN: Conditional execution. Bypassed in DEBUG builds for developer productivity.
 */
class RaspManager(private val context: Context) {

    /**
     * Performs a full security environment sweep.
     * @return true if the environment is safe (or if in debug mode), false otherwise.
     */
    fun isEnvironmentSecure(): Boolean {
        // ALWAYS ALLOW IN DEBUG - We don't want to block our own development
        if (BuildConfig.DEBUG) return true
        
        return !isRooted() && !isEmulator() && !isFridaDetected() && !isDebuggerAttached()
    }

    /**
     * Checks for common su binaries and test-keys.
     */
    private fun isRooted(): Boolean {
        val buildTags = Build.TAGS
        if (buildTags != null && buildTags.contains("test-keys")) return true

        val paths = arrayOf(
            "/system/app/Superuser.apk", "/sbin/su", "/system/bin/su", "/system/xbin/su",
            "/data/local/xbin/su", "/data/local/bin/su", "/system/sd/xbin/su",
            "/system/bin/failsafe/su", "/data/local/su", "/su/bin/su"
        )
        return paths.any { File(it).exists() }
    }

    /**
     * Detects if the app is running on an emulator.
     */
    private fun isEmulator(): Boolean {
        return (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"))
                || Build.FINGERPRINT.contains("generic")
                || Build.FINGERPRINT.contains("unknown")
                || Build.HARDWARE.contains("goldfish")
                || Build.HARDWARE.contains("ranchu")
                || Build.MODEL.contains("google_sdk")
                || Build.MODEL.contains("Emulator")
                || Build.MODEL.contains("Android SDK built for x86")
                || Build.MANUFACTURER.contains("Genymotion")
                || Build.PRODUCT.contains("sdk_google")
                || Build.PRODUCT.contains("google_sdk")
                || Build.PRODUCT == "sdk"
                || Build.PRODUCT.startsWith("sdk_")
                || Build.PRODUCT.contains("vbox86p")
                || Build.PRODUCT.contains("emulator")
                || Build.PRODUCT.contains("simulator")
    }

    /**
     * Scans process maps for Frida or other hooking strings.
     */
    private fun isFridaDetected(): Boolean {
        return try {
            File("/proc/self/maps").bufferedReader().useLines { lines ->
                lines.any { it.contains("frida", ignoreCase = true) }
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Checks if a debugger is connected to the process.
     */
    private fun isDebuggerAttached(): Boolean {
        return android.os.Debug.isDebuggerConnected()
    }
}
