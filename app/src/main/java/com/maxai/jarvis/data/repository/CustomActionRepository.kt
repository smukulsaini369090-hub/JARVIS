package com.maxai.jarvis.data.repository

import com.maxai.jarvis.data.db.CustomActionDao
import com.maxai.jarvis.data.model.CustomAction
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CustomActionRepository @Inject constructor(
    private val customActionDao: CustomActionDao
) {
    fun getAllCustomActions(): Flow<List<CustomAction>> = customActionDao.getAllCustomActions()

    suspend fun deleteCustomAction(action: CustomAction) {
        customActionDao.deleteCustomAction(action)
    }
}
