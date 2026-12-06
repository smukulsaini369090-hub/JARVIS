package com.maxai.jarvis.data.security

import android.content.Context
import com.maxai.jarvis.di.createResilientEncryptedPrefs
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiKeyManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val sharedPreferences = createResilientEncryptedPrefs(context, "gemini_secure_prefs")

    companion object {
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_LAST_WORKING_MODEL = "last_working_model"

        val GEMINI_MODEL_PIPELINE = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.5-pro",
            "gemini-2.0-flash",
            "gemini-2.0-flash-lite",
            "gemini-1.5-flash",
            "gemini-1.5-flash-8b",
            "gemini-1.5-pro"
        )
    }

    fun saveApiKey(key: String) {
        sharedPreferences.edit().putString(KEY_GEMINI_API, key).apply()
    }

    fun getApiKey(): String? {
        val savedKey = sharedPreferences.getString(KEY_GEMINI_API, null)
        if (savedKey.isNullOrBlank() && com.maxai.jarvis.BuildConfig.DEFAULT_GEMINI_KEY.isNotBlank()) {
            return com.maxai.jarvis.BuildConfig.DEFAULT_GEMINI_KEY
        }
        return savedKey
    }

    fun clearApiKey() {
        sharedPreferences.edit().remove(KEY_GEMINI_API).apply()
    }

    fun clearAll() {
        sharedPreferences.edit().clear().commit()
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
        return sharedPreferences.getString(KEY_LAST_WORKING_MODEL, null) ?: GEMINI_MODEL_PIPELINE.first()
    }

    fun saveWorkingModel(modelName: String) {
        sharedPreferences.edit().putString(KEY_LAST_WORKING_MODEL, modelName).apply()
    }

    fun getOrderedModelPipeline(): List<String> {
        val preferred = getWorkingModel()
        val rest = GEMINI_MODEL_PIPELINE.filter { it != preferred }
        return listOf(preferred) + rest
    }
}
