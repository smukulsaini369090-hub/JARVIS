package com.maxai.jarvis.util

import android.content.Context
import java.util.Calendar

object ContextEngine {

    data class Suggestion(
        val type: String, // "LOW_BATTERY", "HIGH_TEMP", "NIGHT_ROUTINE"
        val text: String,
        val action: AiAction? = null
    )

    fun getProactiveSuggestion(context: Context): Suggestion? {
        val monitor = MaxAiSystemMonitor(context)
        val battery = monitor.getBatteryLevel()
        val charging = monitor.isCharging()
        val temp = monitor.getDeviceTemperature()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return resolveProactiveSuggestion(battery, charging, temp, hour)
    }

    internal fun resolveProactiveSuggestion(
        batteryLevel: Int,
        isCharging: Boolean,
        temperatureC: Float,
        hourOfDay: Int
    ): Suggestion? {
        if (batteryLevel in 0 until 20 && !isCharging) {
            return Suggestion(
                "LOW_BATTERY",
                "Sir, battery is low, at $batteryLevel percent. Shall I enable power saving or dim the brightness?",
                AiAction(type = "SYSTEM_CONTROL", target = "brightness", value = "10%")
            )
        }

        if (temperatureC > 45f) {
            return Suggestion(
                "HIGH_TEMP",
                "Sir, the device is heating up ($temperatureC degrees). I recommend closing heavy background apps.",
                AiAction(type = "NAVIGATION", value = "recents")
            )
        }

        if (hourOfDay >= 22 || hourOfDay < 5) {
            return Suggestion(
                "NIGHT_ROUTINE",
                "Sir, it is late. Shall I set your morning alarm for 7 AM?",
                AiAction(type = "ALARM", time = "07:00")
            )
        }

        return null
    }
}
