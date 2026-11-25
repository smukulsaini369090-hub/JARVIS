package com.maxai.jarvis.util

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import java.io.File

class MaxAiSystemMonitor(private val context: Context) {

    /**
     * Returns battery percentage as Int (0-100)
     */
    fun getBatteryLevel(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100 / scale) else -1
    }

    /**
     * Returns true if phone is charging
     */
    fun isCharging(): Boolean {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    /**
     * Returns internal storage status as a formatted string
     */
    fun getStorageInfo(): String {
        val path: File = Environment.getDataDirectory()
        val stat = StatFs(path.path)
        val blockSize = stat.blockSizeLong
        val availableBlocks = stat.availableBlocksLong
        val totalBlocks = stat.blockCountLong
        
        val freeGb = (availableBlocks * blockSize) / (1024 * 1024 * 1024)
        val totalGb = (totalBlocks * blockSize) / (1024 * 1024 * 1024)
        
        return "$freeGb GB free out of $totalGb GB"
    }

    /**
     * Returns RAM usage as a percentage
     */
    fun getRamUsage(): Int {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        
        val totalMem = memoryInfo.totalMem
        val availMem = memoryInfo.availMem
        val usedMem = totalMem - availMem
        
        return if (totalMem > 0) ((usedMem * 100) / totalMem).toInt() else -1
    }
    
    /**
     * Returns the current device temperature (battery based)
     */
    fun getDeviceTemperature(): Float {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
    }

    /**
     * Returns true if the device is under heavy load or high temperature.
     */
    fun shouldThrottle(): Boolean {
        val ram = getRamUsage()
        val temp = getDeviceTemperature()
        
        return ram > 90 || temp > 45f
    }

    /**
     * Compiles a full system report
     */
    fun getFullReport(): String {
        val battery = getBatteryLevel()
        val charging = if (isCharging()) "charging" else "not charging"
        val storage = getStorageInfo()
        val ram = getRamUsage()
        val temp = getDeviceTemperature()
        
        return "Sir, battery is at $battery percent and it is currently $charging. " +
               "Device temperature is $temp degrees. Internal storage has $storage. RAM usage is at $ram percent."
    }
}
