package com.maxai.jarvis.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "knowledge")
data class Knowledge(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val category: String, // e.g., "CLIPBOARD", "PERSONAL", "FACT"
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)
