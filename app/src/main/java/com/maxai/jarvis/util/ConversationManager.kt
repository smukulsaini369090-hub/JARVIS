package com.maxai.jarvis.util

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.maxai.jarvis.di.createResilientEncryptedPrefs
import timber.log.Timber
import java.io.File

data class ConversationTurn(
    val prompt: String,
    val action: AiAction?
)

object ConversationManager {
    private val lock = Any()
    private val ioLock = Any()
    private val history = mutableListOf<ConversationTurn>()
    private const val MAX_HISTORY = 5
    private const val LEGACY_HISTORY_FILE = "conversation_history.json"
    private const val SECURE_CONV_PREFS = "maxai_conv_secure"
    private const val KEY_HISTORY_JSON = "history_json"

    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    private fun securePrefs(context: Context): SharedPreferences {
        cachedPrefs?.let { return it }
        return synchronized(ioLock) {
            cachedPrefs?.let { return it }
            val appContext = context.applicationContext ?: context
            val prefs = createResilientEncryptedPrefs(appContext, SECURE_CONV_PREFS)
            cachedPrefs = prefs
            prefs
        }
    }

    private fun encodeTurnsJson(snapshot: List<ConversationTurn>): String {
        val arr = JsonArray()
        for (turn in snapshot) {
            val item = JsonObject().apply {
                addProperty("prompt", turn.prompt)
                turn.action?.let { add("action", MessageParser.aiActionToJsonObject(it)) }
            }
            arr.add(item)
        }
        return arr.toString()
    }

    private fun decodeTurnsJson(rawJson: String): List<ConversationTurn>? {
        val arr = runCatching { JsonParser.parseString(rawJson) }.getOrNull()
            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val restored = mutableListOf<ConversationTurn>()
        for (el in arr) {
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val promptEl = obj.get("prompt") ?: continue
            if (!promptEl.isJsonPrimitive) continue
            val actionObj = obj.get("action")?.takeIf { it.isJsonObject }?.asJsonObject
            val action = actionObj?.let { MessageParser.aiActionFromJsonObject(it) }
            restored.add(ConversationTurn(prompt = promptEl.asString, action = action))
        }
        return restored
    }

    fun record(prompt: String, action: AiAction?, context: Context? = null) {
        LastActionRegistry.record(prompt, action)
        synchronized(ioLock) {
            val snapshot = synchronized(lock) {
                if (history.size >= MAX_HISTORY) {
                    history.removeAt(0)
                }
                history.add(ConversationTurn(prompt, action))
                Timber.d("Recorded conversation turn (history size: ${history.size})")
                history.toList()
            }
            context?.let { persistHistory(it, snapshot) }
        }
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
        synchronized(ioLock) {
            try {
                val appContext = context.applicationContext ?: context
                val prefs = securePrefs(appContext)
                var json = prefs.getString(KEY_HISTORY_JSON, null)

                // Migrate legacy unencrypted cache file once and delete plaintext copy only after commit
                val legacyFile = File(appContext.cacheDir, LEGACY_HISTORY_FILE)
                if (json.isNullOrBlank() && legacyFile.exists()) {
                    val migratedJson = legacyFile.readText()
                    if (prefs.edit().putString(KEY_HISTORY_JSON, migratedJson).commit()) {
                        json = migratedJson
                        runCatching { legacyFile.delete() }
                    }
                } else if (legacyFile.exists()) {
                    runCatching { legacyFile.delete() }
                }

                if (!json.isNullOrBlank()) {
                    val restored = decodeTurnsJson(json)
                    if (restored != null) {
                        synchronized(lock) {
                            history.clear()
                            history.addAll(restored)
                            Timber.d("Restored ${history.size} conversation turns from encrypted storage.")
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to restore history")
            }
        }
    }

    private fun persistHistory(context: Context, snapshot: List<ConversationTurn>) {
        try {
            val appContext = context.applicationContext ?: context
            val prefs = securePrefs(appContext)
            val json = encodeTurnsJson(snapshot)
            if (prefs.edit().putString(KEY_HISTORY_JSON, json).commit()) {
                val legacyFile = File(appContext.cacheDir, LEGACY_HISTORY_FILE)
                if (legacyFile.exists()) {
                    runCatching { legacyFile.delete() }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to persist history")
        }
    }

    fun clear(context: Context? = null) {
        synchronized(ioLock) {
            synchronized(lock) {
                history.clear()
            }
            context?.let { ctx ->
                val appContext = ctx.applicationContext ?: ctx
                runCatching {
                    securePrefs(appContext).edit().clear().commit()
                }
                val legacyFile = File(appContext.cacheDir, LEGACY_HISTORY_FILE)
                if (legacyFile.exists()) {
                    runCatching { legacyFile.delete() }
                }
            }
        }
    }
}
