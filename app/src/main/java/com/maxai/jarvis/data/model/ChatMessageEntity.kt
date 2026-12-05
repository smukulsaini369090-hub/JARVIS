package com.maxai.jarvis.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persistent chat message stored inside the SQLCipher-encrypted Room database.
 * [stableKey] is created once when the message enters the UI so optimistic streaming rows
 * and persisted Room rows share identical LazyColumn identity.
 */
@Entity(
    tableName = "chat_messages",
    indices = [
        Index(value = ["sessionId", "timestamp"]),
        Index(value = ["stableKey"], unique = true)
    ]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val stableKey: String,
    val sessionId: String,
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val modelUsed: String? = null,
    val isError: Boolean = false
)
