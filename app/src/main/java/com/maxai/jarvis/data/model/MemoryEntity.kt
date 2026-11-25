package com.maxai.jarvis.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entity representing learned long-term contextual facts, preferences, and user habits stored on-device.
 */
@Entity(tableName = "contextual_memory")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // "PREFERENCE", "RELATION", "HABIT", "CONTACT", "SYSTEM"
    val key: String,       // e.g. "business_call_app", "mom_name", "preferred_music_app"
    val value: String,     // e.g. "WhatsApp", "Suresh", "Spotify"
    val confidence: Float = 1.0f,
    val timestamp: Long = System.currentTimeMillis()
)
