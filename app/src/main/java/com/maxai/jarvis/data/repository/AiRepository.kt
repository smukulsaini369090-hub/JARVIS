package com.maxai.jarvis.data.repository

import android.content.Context
import com.maxai.jarvis.data.model.NotificationCategory
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.ContextManager
import com.maxai.jarvis.util.MessageParser
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.SystemPromptRegistry
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keyManager: GeminiKeyManager,
    private val knowledgeDao: com.maxai.jarvis.data.db.KnowledgeDao,
    private val preferenceManager: PreferenceManager,
    private val contextManager: ContextManager,
    private val promptRegistry: SystemPromptRegistry
) {
    suspend fun saveKnowledge(category: String, content: String) {
        knowledgeDao.insertKnowledge(com.maxai.jarvis.data.model.Knowledge(category = category, content = content))
    }
    suspend fun parseCommand(command: String, history: String, entityContext: String): AiAction? {
        val cloudKey = keyManager.getApiKey()
        val action = if (!cloudKey.isNullOrBlank()) {
            MessageParser.parseWithCloud(context, command, cloudKey, preferenceManager, history, entityContext, keyManager, promptRegistry)
        } else {
            MessageParser.parseAsync(context, command, history, entityContext)
        }
        if (action != null) {
            contextManager.recordTurn(command, action)
        }
        return action
    }

    suspend fun streamChat(command: String, onChunkReceived: (String) -> Unit) {
        val cloudKey = keyManager.getApiKey()
        if (!cloudKey.isNullOrBlank()) {
            MessageParser.generateStreamWithGemini(
                apiKey = cloudKey,
                prompt = "You are MAX AI / JARVIS, an advanced AI Assistant. Answer concisely and conversationally for voice output: $command",
                keyManager = keyManager,
                onChunkReceived = onChunkReceived
            )
        }
    }

    suspend fun analyzeShoppingContext(screenDescription: String): Pair<String, String>? {
        val cloudKey = keyManager.getApiKey() ?: return null
        return MessageParser.analyzeShopping(screenDescription, cloudKey, keyManager)
    }

    suspend fun classifyNotification(appName: String, title: String, content: String): NotificationCategory {
        val cloudKey = keyManager.getApiKey() ?: return NotificationCategory.UNCERTAIN
        return MessageParser.classifyNotification(appName, title, content, cloudKey, keyManager)
    }

    fun forceUnload() {
        MessageParser.forceUnload()
    }
}
