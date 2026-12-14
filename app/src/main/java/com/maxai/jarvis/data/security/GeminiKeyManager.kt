package com.maxai.jarvis.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.VisibleForTesting
import com.maxai.jarvis.di.createResilientEncryptedPrefs
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiKeyManager @VisibleForTesting internal constructor(
    private val sharedPreferences: SharedPreferences
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        createResilientEncryptedPrefs(context, "gemini_secure_prefs")
    )

    companion object {
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_LAST_WORKING_MODEL = "last_working_model"
        private const val KEY_CACHED_MODELS = "cached_gemini_models"
        private const val KEY_CACHED_MODELS_TS = "cached_gemini_models_ts"
        internal const val MODEL_CACHE_TTL_MS = 6L * 60L * 60L * 1000L

        val GEMINI_MODEL_PIPELINE = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.5-flash",
            "gemini-3-flash-preview",
            "gemini-2.5-flash-lite",
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash",
            "gemini-2.0-flash-lite"
        )
    }

    private val _hasValidKeyFlow = MutableStateFlow(!getApiKey().isNullOrBlank())
    val hasValidKeyFlow: StateFlow<Boolean> = _hasValidKeyFlow.asStateFlow()

    fun saveApiKey(key: String) {
        sharedPreferences.edit()
            .putString(KEY_GEMINI_API, key)
            .remove(KEY_CACHED_MODELS_TS)
            .apply()
        _hasValidKeyFlow.value = hasValidKey()
    }

    fun getApiKey(): String? {
        val savedKey = sharedPreferences.getString(KEY_GEMINI_API, null)
        if (savedKey.isNullOrBlank() && com.maxai.jarvis.BuildConfig.DEFAULT_GEMINI_KEY.isNotBlank()) {
            return com.maxai.jarvis.BuildConfig.DEFAULT_GEMINI_KEY
        }
        return savedKey
    }

    fun clearApiKey() {
        sharedPreferences.edit()
            .remove(KEY_GEMINI_API)
            .remove(KEY_LAST_WORKING_MODEL)
            .remove(KEY_CACHED_MODELS)
            .remove(KEY_CACHED_MODELS_TS)
            .apply()
        _hasValidKeyFlow.value = hasValidKey()
    }

    fun clearAll() {
        sharedPreferences.edit().clear().commit()
        _hasValidKeyFlow.value = false
    }

    fun hasValidKey(): Boolean = !getApiKey().isNullOrBlank()

    fun isUserCustomKeySet(): Boolean {
        return !sharedPreferences.getString(KEY_GEMINI_API, null).isNullOrBlank()
    }

    fun getMaskedApiKey(): String {
        val key = getApiKey() ?: return "No key configured"
        if (key.length <= 8) return "••••••••"
        return "${key.take(6)}••••••••${key.takeLast(4)}"
    }

    fun getEncryptionInfo(): String {
        return "AES-256 GCM (Hardware-backed Android KeyStore)"
    }

    fun getWorkingModel(): String {
        return sharedPreferences.getString(KEY_LAST_WORKING_MODEL, null)?.takeIf { it.isNotBlank() }
            ?: getCachedDiscoveredModels().firstOrNull()
            ?: GEMINI_MODEL_PIPELINE.first()
    }

    fun saveWorkingModel(modelName: String) {
        val clean = modelName.removePrefix("models/").trim()
        if (clean.isEmpty()) return
        sharedPreferences.edit().putString(KEY_LAST_WORKING_MODEL, clean).apply()
    }

    fun cacheDiscoveredModels(models: List<String>, nowMs: Long = System.currentTimeMillis()) {
        val normalized = models
            .map { it.removePrefix("models/").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        if (normalized.isEmpty()) return
        val editor = sharedPreferences.edit()
            .putString(KEY_CACHED_MODELS, normalized.joinToString(","))
            .putLong(KEY_CACHED_MODELS_TS, nowMs)
        val currentPreferred = sharedPreferences.getString(KEY_LAST_WORKING_MODEL, null)
        if (!currentPreferred.isNullOrBlank() && currentPreferred !in normalized) {
            editor.remove(KEY_LAST_WORKING_MODEL)
        }
        editor.apply()
    }

    fun getCachedDiscoveredModels(): List<String> {
        val raw = sharedPreferences.getString(KEY_CACHED_MODELS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    fun needsModelDiscovery(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (getCachedDiscoveredModels().isEmpty()) return true
        val lastFetch = sharedPreferences.getLong(KEY_CACHED_MODELS_TS, 0L)
        return (nowMs - lastFetch) > MODEL_CACHE_TTL_MS || nowMs < lastFetch
    }

    fun invalidateModel(modelName: String) {
        val clean = modelName.removePrefix("models/").trim()
        if (clean.isEmpty()) return
        val editor = sharedPreferences.edit()
        if (sharedPreferences.getString(KEY_LAST_WORKING_MODEL, null) == clean) {
            editor.remove(KEY_LAST_WORKING_MODEL)
        }
        val cached = getCachedDiscoveredModels()
        if (clean in cached) {
            val filtered = cached.filter { it != clean }
            if (filtered.isEmpty()) {
                editor.remove(KEY_CACHED_MODELS).remove(KEY_CACHED_MODELS_TS)
            } else {
                editor.putString(KEY_CACHED_MODELS, filtered.joinToString(","))
            }
        }
        editor.apply()
    }

    fun getOrderedModelPipeline(): List<String> {
        val preferred = sharedPreferences.getString(KEY_LAST_WORKING_MODEL, null)?.takeIf { it.isNotBlank() }
        val cached = getCachedDiscoveredModels()
        val combined = buildList {
            if (preferred != null) add(preferred)
            addAll(cached)
            addAll(GEMINI_MODEL_PIPELINE)
        }
        return combined.distinct()
    }
}
