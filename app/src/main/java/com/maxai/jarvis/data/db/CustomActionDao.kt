package com.maxai.jarvis.data.db

import androidx.room.*
import com.maxai.jarvis.data.model.CustomAction
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomActionDao {
    @Query("SELECT * FROM custom_actions")
    fun getAllCustomActions(): Flow<List<CustomAction>>

    @Query("SELECT * FROM custom_actions WHERE LOWER(command) = LOWER(:command) LIMIT 1")
    suspend fun findActionByCommand(command: String): CustomAction?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomAction(action: CustomAction)

    @Delete
    suspend fun deleteCustomAction(action: CustomAction)

    @Query("DELETE FROM custom_actions")
    suspend fun deleteAllCustomActions()
}
