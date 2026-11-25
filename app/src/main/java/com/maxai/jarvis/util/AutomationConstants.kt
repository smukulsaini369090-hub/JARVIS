package com.maxai.jarvis.util

object AutomationConstants {
    // Action Types
    const val TYPE_MESSAGING = "MESSAGING"
    const val TYPE_SYSTEM_CONTROL = "SYSTEM_CONTROL"
    const val TYPE_NAVIGATION = "NAVIGATION"
    const val TYPE_AUTOMATION = "AUTOMATION"
    const val TYPE_OPEN_APP = "OPEN_APP"
    const val TYPE_SEARCH = "SEARCH"
    const val TYPE_CALL = "CALL"
    const val TYPE_CHAT = "CHAT"
    const val TYPE_MEDIA = "MEDIA"
    const val TYPE_ALARM = "ALARM"
    const val TYPE_TIMER = "TIMER"
    const val TYPE_STOPWATCH = "STOPWATCH"
    const val TYPE_NOTE = "NOTE"
    const val TYPE_TRANSLATION = "TRANSLATION"
    const val TYPE_CALCULATION = "CALCULATION"
    const val TYPE_SEMANTIC_CLICK = "SEMANTIC_CLICK"
    const val TYPE_EXTRACT_DATA = "EXTRACT_DATA"
    const val TYPE_DICTATION = "DICTATION"

    // Package Names
    const val PKG_SYSTEM_UI = "com.android.systemui"
    const val PKG_SETTINGS = "com.android.settings"
    const val PKG_WHATSAPP = "com.whatsapp"
    const val PKG_TELEGRAM = "org.telegram.messenger"
    const val PKG_YOUTUBE = "com.google.android.youtube"
    const val PKG_SPOTIFY = "com.spotify.music"
    const val PKG_AMAZON = "com.amazon.mShop.android.shopping"
    const val PKG_FLIPKART = "com.flipkart.android"

    // Delays & Timeouts
    const val GESTURE_STROKE_MS = 150L
    const val ACTION_DELAY_MS = 1200L
    const val STEP_RETRY_ATTEMPTS = 5
}

object AutomationUtils {
    fun extractNumber(text: String): Int? {
        val digits = text.filter { it.isDigit() }
        return digits.toIntOrNull()
    }

    fun normalizeToggleCommand(command: String): String {
        return command
            .replace(Regex("(?i)\\b(turn|switch|toggle|set)\\b"), "")
            .replace(Regex("(?i)\\b(on|off|band|chalu)\\b"), "")
            .trim()
    }

    fun extractTime(text: String): String? {
        val timeRegex = Regex("\\b([01]?[0-9]|2[0-3]):[0-5][0-9]\\b")
        return timeRegex.find(text)?.value
    }

    fun extractSeconds(text: String): Int? {
        val minutesMatch = Regex("(\\d+)\\s*(min|minute|m)").find(text)
        if (minutesMatch != null) {
            return minutesMatch.groupValues[1].toIntOrNull()?.times(60)
        }
        val secondsMatch = Regex("(\\d+)\\s*(sec|second|s)").find(text)
        if (secondsMatch != null) {
            return secondsMatch.groupValues[1].toIntOrNull()
        }
        return extractNumber(text)
    }
}
