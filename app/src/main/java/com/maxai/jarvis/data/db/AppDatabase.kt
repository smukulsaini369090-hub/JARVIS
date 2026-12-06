package com.maxai.jarvis.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.maxai.jarvis.data.model.ChatMessageEntity
import com.maxai.jarvis.data.model.ChatSessionEntity
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.data.model.Knowledge
import com.maxai.jarvis.data.model.MemoryEntity
import com.maxai.jarvis.data.model.Note
import com.maxai.jarvis.data.model.User

@Database(
    entities = [
        Note::class,
        User::class,
        CustomAction::class,
        Knowledge::class,
        MemoryEntity::class,
        ChatMessageEntity::class,
        ChatSessionEntity::class
    ],
    version = 7,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun userDao(): UserDao
    abstract fun customActionDao(): CustomActionDao
    abstract fun knowledgeDao(): KnowledgeDao
    abstract fun memoryDao(): MemoryDao
    abstract fun chatDao(): ChatDao

    companion object {
        /**
         * Non-destructive v5 -> v6 migration adding persistent `chat_messages` storage
         * while preserving existing user, note, knowledge, memory, and custom-action tables.
         */
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `stableKey` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `modelUsed` TEXT,
                        `isError` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chat_messages_sessionId_timestamp` ON `chat_messages` (`sessionId`, `timestamp`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_chat_messages_stableKey` ON `chat_messages` (`stableKey`)"
                )
            }
        }

        /**
         * Non-destructive v6 -> v7 migration adding `chat_sessions` metadata and backfilling any
         * pre-existing conversation sessions from `chat_messages` without losing history.
         */
        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_sessions` (
                        `sessionId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        PRIMARY KEY(`sessionId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chat_sessions_isPinned_updatedAt` ON `chat_sessions` (`isPinned`, `updatedAt`)"
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `chat_sessions` (`sessionId`, `title`, `createdAt`, `updatedAt`, `isPinned`)
                    SELECT
                        m.sessionId,
                        COALESCE(
                            NULLIF(
                                TRIM(
                                    (
                                        SELECT SUBSTR(m2.content, 1, 60)
                                        FROM `chat_messages` m2
                                        WHERE m2.sessionId = m.sessionId AND m2.role = 'user'
                                        ORDER BY m2.timestamp ASC, m2.id ASC
                                        LIMIT 1
                                    )
                                ),
                                ''
                            ),
                            'Previous Conversation'
                        ),
                        MIN(m.timestamp),
                        MAX(m.timestamp),
                        0
                    FROM `chat_messages` m
                    GROUP BY m.sessionId
                    """.trimIndent()
                )
            }
        }
    }
}
