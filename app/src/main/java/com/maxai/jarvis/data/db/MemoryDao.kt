package com.maxai.jarvis.data.db

import androidx.room.*
import com.maxai.jarvis.data.model.MemoryEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room DAO for managing persistent, long-term contextual memory entries.
 */
@Dao
interface MemoryDao {
    @Query("SELECT * FROM contextual_memory ORDER BY timestamp DESC")
    fun getAllMemoriesFlow(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM contextual_memory ORDER BY timestamp DESC")
    suspend fun getAllMemories(): List<MemoryEntity>

    @Query("SELECT * FROM contextual_memory WHERE category = :category ORDER BY timestamp DESC")
    suspend fun getMemoriesByCategory(category: String): List<MemoryEntity>

    @Query("SELECT * FROM contextual_memory WHERE `key` = :key LIMIT 1")
    suspend fun getMemoryByKey(key: String): MemoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateMemory(memory: MemoryEntity)

    @Delete
    suspend fun deleteMemory(memory: MemoryEntity)

    @Query("DELETE FROM contextual_memory WHERE `key` = :key")
    suspend fun deleteMemoryByKey(key: String)

    @Query("DELETE FROM contextual_memory")
    suspend fun clearAllMemories()
}
