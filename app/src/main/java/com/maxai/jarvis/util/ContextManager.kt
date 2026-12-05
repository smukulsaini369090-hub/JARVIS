package com.maxai.jarvis.util

import android.content.Context
import com.maxai.jarvis.data.db.MemoryDao
import com.maxai.jarvis.data.model.MemoryEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class SessionTurn(
    val prompt: String,
    val actionType: String?,
    val recipient: String?,
    val target: String?,
    val platform: String?,
    val timestamp: Long = System.currentTimeMillis()
)

data class ScreenContextState(
    val packageName: String? = null,
    val visualSummary: String? = null,
    val lastUpdated: Long = System.currentTimeMillis()
)

/**
 * Context Manager: Coordinates offline short-term sliding-window conversation turns,
 * current screen UI state, and persistent long-term Room DB facts for context injection.
 */
@Singleton
class ContextManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val memoryDao: MemoryDao
) {
    private val historyMutex = Mutex()
    private val slidingWindowHistory = mutableListOf<SessionTurn>()
    private var currentScreenState = ScreenContextState()

    companion object {
        private const val MAX_SLIDING_TURNS = 5
    }

    // --- Short-Term Session Memory (Sliding Window) ---

    suspend fun recordTurn(prompt: String, action: AiAction?) = historyMutex.withLock {
        if (slidingWindowHistory.size >= MAX_SLIDING_TURNS) {
            slidingWindowHistory.removeAt(0)
        }
        slidingWindowHistory.add(
            SessionTurn(
                prompt = prompt,
                actionType = action?.type,
                recipient = action?.recipient,
                target = action?.target,
                platform = action?.platform
            )
        )
        Timber.d("ContextManager: Recorded turn '$prompt'. History size: ${slidingWindowHistory.size}")
    }

    fun updateScreenState(packageName: String?, visualSummary: String?) {
        currentScreenState = ScreenContextState(
            packageName = packageName,
            visualSummary = visualSummary
        )
    }

    suspend fun clearShortTermMemory() {
        historyMutex.withLock {
            slidingWindowHistory.clear()
        }
        currentScreenState = ScreenContextState()
    }

    suspend fun getShortTermSummary(): String = historyMutex.withLock {
        if (slidingWindowHistory.isEmpty()) return "None"
        val sb = StringBuilder()
        slidingWindowHistory.forEachIndexed { index, turn ->
            sb.append("[Turn ${index + 1}] User: '${turn.prompt}' | Action: ${turn.actionType ?: "None"} | Recipient: ${turn.recipient ?: "None"} | Platform: ${turn.platform ?: "None"} | Target: ${turn.target ?: "None"}\n")
        }
        return sb.toString().trim()
    }

    // --- Persistent Long-Term Memory (Room DB) ---

    suspend fun savePreference(key: String, value: String, category: String = "PREFERENCE") = withContext(Dispatchers.IO) {
        val entity = MemoryEntity(
            category = category.uppercase(),
            key = key.lowercase().trim(),
            value = value.trim()
        )
        memoryDao.insertOrUpdateMemory(entity)
        Timber.i("ContextManager: Saved long-term memory [$category] '${key.lowercase()}' = '$value'")
    }

    suspend fun getFact(key: String): String? = withContext(Dispatchers.IO) {
        return@withContext memoryDao.getMemoryByKey(key.lowercase().trim())?.value
    }

    fun getAllMemoriesFlow(): Flow<List<MemoryEntity>> = memoryDao.getAllMemoriesFlow()

    suspend fun getLongTermFactsSummary(): String = withContext(Dispatchers.IO) {
        val memories = memoryDao.getAllMemories()
        if (memories.isEmpty()) return@withContext "None"
        return@withContext memories.joinToString("\n") { "- [${it.category}] ${it.key}: ${it.value}" }
    }

    // --- Context Injector Prompt Builder ---

    suspend fun buildInjectedPrompt(userCommand: String, activeScreenDescription: String = ""): String {
        val longTermFacts = getLongTermFactsSummary()
        val shortTermHistory = getShortTermSummary()
        val activePackage = currentScreenState.packageName ?: "System"
        val visualSummary = activeScreenDescription.ifBlank { currentScreenState.visualSummary ?: "No visual summary available" }

        return """
            LONG_TERM_USER_MEMORY:
            $longTermFacts

            SHORT_TERM_CONVERSATION_HISTORY:
            $shortTermHistory

            ACTIVE_SCREEN_CONTEXT:
            Package: $activePackage
            UI Summary: $visualSummary

            USER_COMMAND:
            "$userCommand"
        """.trimIndent()
    }
}
