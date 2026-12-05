package com.maxai.jarvis.util

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import timber.log.Timber
import java.io.File

data class ConversationTurn(
    val prompt: String,
    val action: AiAction?
)

object ConversationManager {
    private val lock = Any()
    private val history = mutableListOf<ConversationTurn>()
    private const val MAX_HISTORY = 5
    private const val HISTORY_FILE = "conversation_history.json"

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
    private val listType = Types.newParameterizedType(List::class.java, ConversationTurn::class.java)
    private val adapter = moshi.adapter<List<ConversationTurn>>(listType)

    fun record(prompt: String, action: AiAction?, context: Context? = null) {
        LastActionRegistry.record(prompt, action)
        val snapshot = synchronized(lock) {
            if (history.size >= MAX_HISTORY) {
                history.removeAt(0)
            }
            history.add(ConversationTurn(prompt, action))
            Timber.d("Recorded turn: $prompt. History size: ${history.size}")
            history.toList()
        }
        context?.let { persistHistory(it, snapshot) }
    }

    fun getContextSummary(): String {
        val snapshot = synchronized(lock) { history.toList() }
        if (snapshot.isEmpty()) return "None"

        val summary = StringBuilder()
        snapshot.forEachIndexed { index, turn ->
            val recipient = turn.action?.recipient ?: "None"
            val target = turn.action?.target ?: "None"
            val platform = turn.action?.platform ?: "None"
            summary.append("[Turn ${index + 1}] User: '${turn.prompt}' | Action: ${turn.action?.type ?: "Unknown"} | Recipient: $recipient | Platform: $platform | Target: $target\n")
        }
        return summary.toString()
    }

    fun restoreHistory(context: Context) {
        try {
            val file = File(context.cacheDir, HISTORY_FILE)
            if (file.exists()) {
                val json = file.readText()
                val restored = adapter.fromJson(json)
                if (restored != null) {
                    synchronized(lock) {
                        history.clear()
                        history.addAll(restored)
                        Timber.d("Restored ${history.size} conversation turns from storage.")
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to restore history")
        }
    }

    private fun persistHistory(context: Context, snapshot: List<ConversationTurn>) {
        try {
            val file = File(context.cacheDir, HISTORY_FILE)
            val json = adapter.toJson(snapshot)
            file.writeText(json)
            Timber.d("History persisted to storage.")
        } catch (e: Exception) {
            Timber.e(e, "Failed to persist history")
        }
    }

    fun clear(context: Context? = null) {
        synchronized(lock) {
            history.clear()
        }
        context?.let {
            val file = File(it.cacheDir, HISTORY_FILE)
            if (file.exists()) file.delete()
        }
    }
}
