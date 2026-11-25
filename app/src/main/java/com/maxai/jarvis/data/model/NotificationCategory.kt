package com.maxai.jarvis.data.model

enum class NotificationCategory {
    IMPORTANT,  // Family, friends, direct messages, urgent work
    USELESS,    // Ads, spam, general updates, promotions
    TRANSACTION, // Bank alerts, OTPs (handle carefully)
    SYSTEM,     // System updates, battery alerts
    UNCERTAIN   // Default when AI is unsure or not used
}
