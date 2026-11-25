package com.maxai.jarvis.data.db

import androidx.room.*
import com.maxai.jarvis.data.model.Knowledge
import kotlinx.coroutines.flow.Flow

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM knowledge ORDER BY timestamp DESC")
    fun getAllKnowledge(): Flow<List<Knowledge>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKnowledge(knowledge: Knowledge)

    @Delete
    suspend fun deleteKnowledge(knowledge: Knowledge)

    @Query("DELETE FROM knowledge")
    suspend fun deleteAllKnowledge()
}
