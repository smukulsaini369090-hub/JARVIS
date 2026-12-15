package com.maxai.jarvis.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.VisibleForTesting
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.maxai.jarvis.di.createResilientEncryptedPrefs
import java.util.concurrent.ConcurrentHashMap

data class RollingSummaryRecord(
    val summary: String,
    val compactedTurnCount: Int,
    val updatedAtMs: Long
)

/**
 * Hardware-backed encrypted per-session store for compacted [RollingSummaryRecord] snapshots.
 * Keeps long chat prompts under token caps without storing unencrypted conversation transcripts.
 */
class SessionRollingSummaryStore @VisibleForTesting internal constructor(
    private val sharedPreferences: SharedPreferences
) {
    private val memoryCache = ConcurrentHashMap<String, RollingSummaryRecord>()

    fun getSummary(sessionId: String): RollingSummaryRecord? {
        if (sessionId.isBlank()) return null
        memoryCache[sessionId]?.let { return it }

        val raw = runCatching { sharedPreferences.getString(keyFor(sessionId), null) }.getOrNull()
            ?: return null
        val obj = runCatching { JsonParser.parseString(raw) }.getOrNull()
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: return null

        val summary = obj.get("summary")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        if (summary.isEmpty()) return null
        val compactedCount = obj.get("compactedTurnCount")?.takeIf { it.isJsonPrimitive }
            ?.let { runCatching { it.asInt }.getOrDefault(0) } ?: 0
        val updatedAtMs = obj.get("updatedAtMs")?.takeIf { it.isJsonPrimitive }
            ?.let { runCatching { it.asLong }.getOrDefault(0L) } ?: 0L

        val record = RollingSummaryRecord(
            summary = summary,
            compactedTurnCount = compactedCount.coerceAtLeast(0),
            updatedAtMs = updatedAtMs
        )
        memoryCache[sessionId] = record
        return record
    }

    fun saveSummary(
        sessionId: String,
        summary: String,
        compactedTurnCount: Int,
        updatedAtMs: Long = System.currentTimeMillis()
    ) {
        if (sessionId.isBlank()) return
        val cleanSummary = summary.trim()
        if (cleanSummary.isEmpty()) {
            clearSession(sessionId)
            return
        }
        val record = RollingSummaryRecord(
            summary = cleanSummary,
            compactedTurnCount = compactedTurnCount.coerceAtLeast(0),
            updatedAtMs = updatedAtMs
        )
        val payload = JsonObject().apply {
            addProperty("summary", record.summary)
            addProperty("compactedTurnCount", record.compactedTurnCount)
            addProperty("updatedAtMs", record.updatedAtMs)
        }.toString()

        memoryCache[sessionId] = record
        runCatching {
            sharedPreferences.edit().putString(keyFor(sessionId), payload).apply()
        }
    }

    fun clearSession(sessionId: String) {
        if (sessionId.isBlank()) return
        memoryCache.remove(sessionId)
        runCatching {
            sharedPreferences.edit().remove(keyFor(sessionId)).apply()
        }
    }

    fun clearAll() {
        memoryCache.clear()
        runCatching {
            sharedPreferences.edit().clear().commit()
        }
    }

    private fun keyFor(sessionId: String): String = "$KEY_PREFIX${sessionId.trim()}"

    companion object {
        private const val PREFS_NAME = "maxai_session_summaries_secure"
        private const val KEY_PREFIX = "rolling_summary_"
        private val lock = Any()

        @Volatile
        private var cachedInstance: SessionRollingSummaryStore? = null

        fun get(context: Context): SessionRollingSummaryStore {
            cachedInstance?.let { return it }
            return synchronized(lock) {
                cachedInstance?.let { return it }
                val appContext = context.applicationContext ?: context
                val prefs = createResilientEncryptedPrefs(appContext, PREFS_NAME)
                val store = SessionRollingSummaryStore(prefs)
                cachedInstance = store
                store
            }
        }

        fun clear(context: Context) {
            synchronized(lock) {
                cachedInstance?.clearAll()
                runCatching {
                    val appContext = context.applicationContext ?: context
                    createResilientEncryptedPrefs(appContext, PREFS_NAME).edit().clear().commit()
                }
            }
        }

        @androidx.annotation.VisibleForTesting
        internal fun installTestInstance(store: SessionRollingSummaryStore?) {
            synchronized(lock) {
                cachedInstance = store
            }
        }
    }
}
