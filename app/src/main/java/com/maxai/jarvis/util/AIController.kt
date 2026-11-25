package com.maxai.jarvis.util

import android.content.Context
import com.maxai.jarvis.data.model.NotificationCategory
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * LLM / API Handler: Coordinates BYOK API Key logic, Chain-of-Thought (CoT) reasoning prompts,
 * intent parsing, shopping context analysis, and notification classification.
 */
@Singleton
class AIController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val aiRepository: AiRepository,
    private val keyManager: GeminiKeyManager
) {
    suspend fun parseCommand(command: String, history: String = "None", entityContext: String = "{}"): AiAction? {
        return aiRepository.parseCommand(command, history, entityContext)
    }

    suspend fun analyzeShoppingContext(screenDescription: String): Pair<String, String>? {
        return aiRepository.analyzeShoppingContext(screenDescription)
    }

    suspend fun classifyNotification(appName: String, title: String, content: String): NotificationCategory {
        return aiRepository.classifyNotification(appName, title, content)
    }

    fun hasValidCloudKey(): Boolean {
        return keyManager.hasValidKey()
    }

    fun getMaskedApiKey(): String {
        return keyManager.getMaskedApiKey()
    }

    fun forceUnload() {
        aiRepository.forceUnload()
    }
}
