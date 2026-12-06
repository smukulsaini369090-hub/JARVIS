package com.maxai.jarvis.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.maxai.jarvis.data.model.ChatMessageEntity
import com.maxai.jarvis.data.model.ChatSessionEntity
import kotlinx.coroutines.flow.Flow

/**
 * Projection joining [ChatSessionEntity] with live message counts and preview snippet for the drawer.
 */
data class ChatSessionSummary(
    val sessionId: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val isPinned: Boolean,
    val messageCount: Int,
    val lastPreview: String?
)

/**
 * Room DAO for persistent multi-session conversational chat history and session management.
 */
@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query(
        """
        SELECT
            s.sessionId,
            s.title,
            s.createdAt,
            s.updatedAt,
            s.isPinned,
            COUNT(m.id) AS messageCount,
            (
                SELECT SUBSTR(m2.content, 1, 96)
                FROM chat_messages m2
                WHERE m2.sessionId = s.sessionId
                ORDER BY m2.timestamp DESC, m2.id DESC
                LIMIT 1
            ) AS lastPreview
        FROM chat_sessions s
        LEFT JOIN chat_messages m ON s.sessionId = m.sessionId
        GROUP BY s.sessionId
        ORDER BY s.isPinned DESC, s.updatedAt DESC
        """
    )
    fun observeSessionSummaries(): Flow<List<ChatSessionSummary>>

    @Query(
        """
        SELECT DISTINCT s.sessionId
        FROM chat_sessions s
        LEFT JOIN chat_messages m ON s.sessionId = m.sessionId
        WHERE :query = ''
           OR instr(LOWER(s.title), LOWER(:query)) > 0
           OR instr(LOWER(COALESCE(m.content, '')), LOWER(:query)) > 0
        """
    )
    fun observeMatchingSessionIds(query: String): Flow<List<String>>

    @Query("SELECT sessionId FROM chat_sessions ORDER BY isPinned DESC, updatedAt DESC LIMIT 1")
    suspend fun getLatestSessionId(): String?

    @Query("SELECT * FROM chat_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getSession(sessionId: String): ChatSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ChatSessionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSessionIfAbsent(session: ChatSessionEntity): Long

    @Query("UPDATE chat_sessions SET title = :title, updatedAt = :updatedAt WHERE sessionId = :sessionId")
    suspend fun renameSession(sessionId: String, title: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE sessionId = :sessionId")
    suspend fun touchSession(sessionId: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET isPinned = :isPinned WHERE sessionId = :sessionId")
    suspend fun setSessionPinned(sessionId: String, isPinned: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity): Long

    @Query("SELECT * FROM chat_messages WHERE stableKey = :stableKey LIMIT 1")
    suspend fun getByStableKey(stableKey: String): ChatMessageEntity?

    @Query("DELETE FROM chat_messages WHERE stableKey = :stableKey")
    suspend fun deleteByStableKey(stableKey: String)

    @Transaction
    suspend fun applyEditedTurn(
        editedMessage: ChatMessageEntity,
        keysToRemove: List<String>,
        updatedAt: Long
    ) {
        upsertMessage(editedMessage)
        keysToRemove.forEach { key -> deleteByStableKey(key) }
        touchSession(editedMessage.sessionId, updatedAt)
    }

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearSession(sessionId: String)

    @Query("DELETE FROM chat_sessions WHERE sessionId = :sessionId")
    suspend fun deleteSessionRecord(sessionId: String)

    @Transaction
    suspend fun deleteSessionWithMessages(sessionId: String) {
        clearSession(sessionId)
        deleteSessionRecord(sessionId)
    }

    @Query("DELETE FROM chat_sessions")
    suspend fun clearAllSessions()

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()
}
