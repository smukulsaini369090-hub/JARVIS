package com.maxai.jarvis.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persistent conversation session metadata stored alongside [ChatMessageEntity] inside the
 * encrypted Room database (`chat_sessions`, introduced in Room v7).
 */
@Entity(
    tableName = "chat_sessions",
    indices = [Index(value = ["isPinned", "updatedAt"])]
)
data class ChatSessionEntity(
    @PrimaryKey val sessionId: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)
