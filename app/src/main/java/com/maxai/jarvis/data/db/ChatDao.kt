package com.maxai.jarvis.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.maxai.jarvis.data.model.ChatMessageEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO for persistent conversational chat history keyed by session and stable message identity.
 */
@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT sessionId FROM chat_messages ORDER BY timestamp DESC, id DESC LIMIT 1")
    suspend fun getLatestSessionId(): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity): Long

    @Query("SELECT * FROM chat_messages WHERE stableKey = :stableKey LIMIT 1")
    suspend fun getByStableKey(stableKey: String): ChatMessageEntity?

    @Query("DELETE FROM chat_messages WHERE stableKey = :stableKey")
    suspend fun deleteByStableKey(stableKey: String)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearSession(sessionId: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()
}
