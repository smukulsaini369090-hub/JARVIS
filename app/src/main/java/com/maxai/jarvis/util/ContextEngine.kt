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
        val temp = monitor.getDeviceTemperature()
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)

        // 1. Low Battery
        if (battery < 20 && !monitor.isCharging()) {
            return Suggestion(
                "LOW_BATTERY",
                "Sir, battery is low, at $battery percent. Shall I enable power saving or dim the brightness?",
                AiAction(type = "SYSTEM_CONTROL", target = "brightness", value = "10%")
            )
        }

        // 2. High Temperature
        if (temp > 45f) {
            return Suggestion(
                "HIGH_TEMP",
                "Sir, the device is heating up ($temp degrees). I recommend closing heavy background apps.",
                AiAction(type = "NAVIGATION", value = "recents")
            )
        }

        // 3. Night Routine (after 10 PM)
        if (hour >= 22 || hour < 5) {
            return Suggestion(
                "NIGHT_ROUTINE",
                "Sir, it is late. Shall I set your morning alarm for 7 AM?",
                AiAction(type = "ALARM", time = "07:00")
            )
        }

        return null
    }
}
