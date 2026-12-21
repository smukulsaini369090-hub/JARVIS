package com.maxai.jarvis.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.VisibleForTesting
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.maxai.jarvis.di.createResilientEncryptedPrefs
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class SecondaryProviderPreset(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val keyConsoleUrl: String
) {
    GROQ(
        id = "groq",
        displayName = "Groq (Llama 3.3 Free)",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        keyConsoleUrl = "https://console.groq.com/keys"
    ),
    CEREBRAS(
        id = "cerebras",
        displayName = "Cerebras (Fast Free Tier)",
        defaultBaseUrl = "https://api.cerebras.ai/v1",
        defaultModel = "llama-3.3-70b",
        keyConsoleUrl = "https://cloud.cerebras.ai/"
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter (Free Models)",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
        keyConsoleUrl = "https://openrouter.ai/keys"
    ),
    CUSTOM(
        id = "custom",
        displayName = "Custom OpenAI-Compatible",
        defaultBaseUrl = "",
        defaultModel = "",
        keyConsoleUrl = ""
    );

    companion object {
        fun fromId(rawId: String?): SecondaryProviderPreset =
            entries.firstOrNull { it.id.equals(rawId?.trim(), ignoreCase = true) } ?: CUSTOM
    }
}

data class FallbackProviderConfig(
    val presetId: String,
    val baseUrl: String,
    val apiKey: String,
    val modelName: String
)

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
        private const val KEY_BACKUP_GEMINI_KEYS = "backup_gemini_keys_json"
        private const val KEY_LAST_WORKING_MODEL = "last_working_model"
        private const val KEY_CACHED_MODELS = "cached_gemini_models"
        private const val KEY_CACHED_MODELS_TS = "cached_gemini_models_ts"
        private const val KEY_FALLBACK_PRESET_ID = "fallback_provider_preset"
        private const val KEY_FALLBACK_BASE_URL = "fallback_provider_base_url"
        private const val KEY_FALLBACK_API_KEY = "fallback_provider_api_key"
        private const val KEY_FALLBACK_MODEL = "fallback_provider_model"
        internal const val MAX_BACKUP_KEYS = 5
        internal const val MODEL_CACHE_TTL_MS = 6L * 60L * 60L * 1000L
        internal const val DEFAULT_INVALID_KEY_COOLDOWN_MS = 5L * 60L * 1000L
        internal const val DEFAULT_FALLBACK_QUOTA_COOLDOWN_MS = 60_000L
        internal const val DEFAULT_FALLBACK_INVALID_COOLDOWN_MS = 5L * 60L * 1000L
        internal const val DEFAULT_FALLBACK_TRANSIENT_COOLDOWN_MS = 15_000L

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

        internal fun maskSecret(key: String?): String {
            val clean = key?.trim() ?: return "No key configured"
            if (clean.isEmpty()) return "No key configured"
            if (clean.length <= 8) return "••••••••"
            return "${clean.take(6)}••••••••${clean.takeLast(4)}"
        }

        private fun keyFingerprint(apiKey: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(apiKey.trim().toByteArray(StandardCharsets.UTF_8))
            return digest.take(12).joinToString("") { "%02x".format(it) }
        }
    }

    private data class KeyCooldownEntry(
        val expiresAtMs: Long,
        val isInvalid: Boolean
    )

    private val keyCooldowns = ConcurrentHashMap<String, KeyCooldownEntry>()
    private val _hasValidKeyFlow = MutableStateFlow(hasValidKey())
    val hasValidKeyFlow: StateFlow<Boolean> = _hasValidKeyFlow.asStateFlow()

    fun saveApiKey(key: String) {
        val clean = key.trim()
        sharedPreferences.edit()
            .putString(KEY_GEMINI_API, clean)
            .remove(KEY_CACHED_MODELS_TS)
            .apply()
        clearKeyCooldown(clean)
        _hasValidKeyFlow.value = hasValidKey()
    }

    fun getApiKey(): String? {
        val savedKey = sharedPreferences.getString(KEY_GEMINI_API, null)
        if (savedKey.isNullOrBlank() && com.maxai.jarvis.BuildConfig.DEFAULT_GEMINI_KEY.isNotBlank()) {
            return com.maxai.jarvis.BuildConfig.DEFAULT_GEMINI_KEY
        }
        return savedKey
    }

    fun getBackupApiKeys(): List<String> {
        val rawJson = sharedPreferences.getString(KEY_BACKUP_GEMINI_KEYS, null).orEmpty()
        if (rawJson.isBlank()) return emptyList()
        val arr = runCatching { JsonParser.parseString(rawJson) }.getOrNull()
            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return buildList {
            for (el in arr) {
                if (el.isJsonPrimitive) {
                    val value = el.asString.trim()
                    if (value.isNotEmpty() && !contains(value)) add(value)
                }
            }
        }
    }

    fun addBackupApiKey(key: String): Boolean {
        val clean = key.trim()
        if (clean.isEmpty()) return false
        val primary = getApiKey()?.trim()
        if (clean == primary) return false
        val current = getBackupApiKeys().toMutableList()
        if (clean in current) return false
        if (current.size >= MAX_BACKUP_KEYS) {
            current.removeAt(0)
        }
        current.add(clean)
        persistBackupKeys(current)
        clearKeyCooldown(clean)
        _hasValidKeyFlow.value = hasValidKey()
        return true
    }

    fun removeBackupApiKeyAt(index: Int) {
        val current = getBackupApiKeys().toMutableList()
        if (index !in current.indices) return
        val removed = current.removeAt(index)
        keyCooldowns.remove(keyFingerprint(removed))
        persistBackupKeys(current)
        _hasValidKeyFlow.value = hasValidKey()
    }

    fun clearBackupApiKeys() {
        getBackupApiKeys().forEach { keyCooldowns.remove(keyFingerprint(it)) }
        sharedPreferences.edit().remove(KEY_BACKUP_GEMINI_KEYS).apply()
        _hasValidKeyFlow.value = hasValidKey()
    }

    fun getMaskedBackupApiKeys(): List<String> = getBackupApiKeys().map { maskSecret(it) }

    /**
     * Returns 0 for primary key, 1..N for backup key slot, or -1 if not found.
     * Preserves stable backup-slot numbering even when cooldown ordering moves keys.
     */
    fun getKeyIndexLabel(apiKey: String): Int {
        val clean = apiKey.trim()
        if (clean.isEmpty()) return -1
        val primary = getApiKey()?.trim()
        if (!primary.isNullOrEmpty() && clean == primary) return 0
        val backupIdx = getBackupApiKeys().indexOf(clean)
        return if (backupIdx >= 0) backupIdx + 1 else -1
    }

    /**
     * Returns distinct configured Gemini keys (`primary` followed by encrypted backup keys),
     * prioritizing healthy keys ahead of rate-limited keys, and quarantined invalid keys last.
     */
    fun getAllApiKeys(nowMs: Long = System.currentTimeMillis()): List<String> {
        val ordered = buildList {
            getApiKey()?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            addAll(getBackupApiKeys())
        }.distinct()
        if (ordered.size <= 1) return ordered

        val healthy = ordered.filter { !isKeyCoolingDown(it, nowMs) }
        val rateLimited = ordered.filter { isKeyRateLimited(it, nowMs) }
        val invalid = ordered.filter { isKeyInvalid(it, nowMs) }
        return healthy + rateLimited + invalid
    }

    fun markKeyRateLimited(
        apiKey: String,
        cooldownMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (apiKey.isBlank() || cooldownMs <= 0L) return
        val fp = keyFingerprint(apiKey)
        val existing = keyCooldowns[fp]
        // Do not downgrade an active invalid-key quarantine into a shorter rate-limit cooldown.
        if (existing != null && existing.isInvalid && nowMs < existing.expiresAtMs) return
        keyCooldowns[fp] = KeyCooldownEntry(expiresAtMs = nowMs + cooldownMs, isInvalid = false)
    }

    fun markKeyInvalid(
        apiKey: String,
        cooldownMs: Long = DEFAULT_INVALID_KEY_COOLDOWN_MS,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (apiKey.isBlank() || cooldownMs <= 0L) return
        keyCooldowns[keyFingerprint(apiKey)] = KeyCooldownEntry(
            expiresAtMs = nowMs + cooldownMs,
            isInvalid = true
        )
    }

    fun isKeyInvalid(
        apiKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val entry = readActiveCooldown(keyFingerprint(apiKey), nowMs) ?: return false
        return entry.isInvalid
    }

    fun isKeyRateLimited(
        apiKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val entry = readActiveCooldown(keyFingerprint(apiKey), nowMs) ?: return false
        return !entry.isInvalid
    }

    fun isKeyCoolingDown(
        apiKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (apiKey.isBlank()) return false
        return readActiveCooldown(keyFingerprint(apiKey), nowMs) != null
    }

    private fun readActiveCooldown(fp: String, nowMs: Long): KeyCooldownEntry? {
        val entry = keyCooldowns[fp] ?: return null
        if (nowMs >= entry.expiresAtMs) {
            keyCooldowns.remove(fp, entry)
            return null
        }
        return entry
    }

    fun clearKeyCooldown(apiKey: String) {
        if (apiKey.isBlank()) return
        keyCooldowns.remove(keyFingerprint(apiKey))
    }

    private fun fallbackCooldownTag(config: FallbackProviderConfig): String =
        "fallback:${keyFingerprint("${config.presetId}|${config.baseUrl}|${config.modelName}|${config.apiKey}")}"

    fun markFallbackRateLimited(
        config: FallbackProviderConfig? = getFallbackProviderConfig(),
        cooldownMs: Long = DEFAULT_FALLBACK_QUOTA_COOLDOWN_MS,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cfg = config ?: return
        if (cooldownMs <= 0L) return
        val tag = fallbackCooldownTag(cfg)
        val existing = keyCooldowns[tag]
        if (existing != null && existing.isInvalid && nowMs < existing.expiresAtMs) return
        keyCooldowns[tag] = KeyCooldownEntry(expiresAtMs = nowMs + cooldownMs, isInvalid = false)
    }

    fun markFallbackInvalid(
        config: FallbackProviderConfig? = getFallbackProviderConfig(),
        cooldownMs: Long = DEFAULT_FALLBACK_INVALID_COOLDOWN_MS,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cfg = config ?: return
        if (cooldownMs <= 0L) return
        keyCooldowns[fallbackCooldownTag(cfg)] = KeyCooldownEntry(
            expiresAtMs = nowMs + cooldownMs,
            isInvalid = true
        )
    }

    fun markFallbackTransientFailure(
        config: FallbackProviderConfig? = getFallbackProviderConfig(),
        cooldownMs: Long = DEFAULT_FALLBACK_TRANSIENT_COOLDOWN_MS,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cfg = config ?: return
        if (cooldownMs <= 0L) return
        val tag = fallbackCooldownTag(cfg)
        val existing = readActiveCooldown(tag, nowMs)
        if (existing != null && nowMs < existing.expiresAtMs) return
        keyCooldowns[tag] = KeyCooldownEntry(expiresAtMs = nowMs + cooldownMs, isInvalid = false)
    }

    fun isFallbackCoolingDown(
        config: FallbackProviderConfig? = getFallbackProviderConfig(),
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val cfg = config ?: return false
        return readActiveCooldown(fallbackCooldownTag(cfg), nowMs) != null
    }

    fun isFallbackInvalid(
        config: FallbackProviderConfig? = getFallbackProviderConfig(),
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val cfg = config ?: return false
        return readActiveCooldown(fallbackCooldownTag(cfg), nowMs)?.isInvalid == true
    }

    fun clearFallbackCooldown(config: FallbackProviderConfig? = getFallbackProviderConfig()) {
        if (config != null) {
            keyCooldowns.remove(fallbackCooldownTag(config))
        } else {
            keyCooldowns.keys.removeIf { it.startsWith("fallback:") }
        }
    }

    fun saveFallbackProvider(
        presetId: String,
        baseUrl: String,
        apiKey: String,
        modelName: String
    ) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val cleanKey = apiKey.trim()
        val cleanModel = modelName.trim()
        clearFallbackCooldown(null)
        sharedPreferences.edit()
            .putString(KEY_FALLBACK_PRESET_ID, SecondaryProviderPreset.fromId(presetId).id)
            .putString(KEY_FALLBACK_BASE_URL, cleanUrl)
            .putString(KEY_FALLBACK_API_KEY, cleanKey)
            .putString(KEY_FALLBACK_MODEL, cleanModel)
            .apply()
        _hasValidKeyFlow.value = hasValidKey()
    }

    fun getFallbackProviderConfig(): FallbackProviderConfig? {
        val key = sharedPreferences.getString(KEY_FALLBACK_API_KEY, null)?.trim().orEmpty()
        val baseUrl = sharedPreferences.getString(KEY_FALLBACK_BASE_URL, null)?.trim().orEmpty()
        val model = sharedPreferences.getString(KEY_FALLBACK_MODEL, null)?.trim().orEmpty()
        if (key.isEmpty() || baseUrl.isEmpty() || model.isEmpty()) return null
        val presetId = sharedPreferences.getString(KEY_FALLBACK_PRESET_ID, null)?.trim()
            ?: SecondaryProviderPreset.CUSTOM.id
        return FallbackProviderConfig(
            presetId = presetId,
            baseUrl = baseUrl.trimEnd('/'),
            apiKey = key,
            modelName = model
        )
    }

    fun hasFallbackProvider(): Boolean = getFallbackProviderConfig() != null

    fun getMaskedFallbackApiKey(): String = maskSecret(getFallbackProviderConfig()?.apiKey)

    fun clearFallbackProvider() {
        clearFallbackCooldown(null)
        sharedPreferences.edit()
            .remove(KEY_FALLBACK_PRESET_ID)
            .remove(KEY_FALLBACK_BASE_URL)
            .remove(KEY_FALLBACK_API_KEY)
            .remove(KEY_FALLBACK_MODEL)
            .apply()
        _hasValidKeyFlow.value = hasValidKey()
    }

    fun clearApiKey() {
        getApiKey()?.let { clearKeyCooldown(it) }
        sharedPreferences.edit()
            .remove(KEY_GEMINI_API)
            .remove(KEY_LAST_WORKING_MODEL)
            .remove(KEY_CACHED_MODELS)
            .remove(KEY_CACHED_MODELS_TS)
            .apply()
        _hasValidKeyFlow.value = hasValidKey()
    }

    fun clearAll() {
        keyCooldowns.clear()
        sharedPreferences.edit().clear().commit()
        _hasValidKeyFlow.value = false
    }

    fun hasValidKey(): Boolean = getAllApiKeys().isNotEmpty() || hasFallbackProvider()

    fun isUserCustomKeySet(): Boolean {
        return !sharedPreferences.getString(KEY_GEMINI_API, null).isNullOrBlank()
    }

    fun hasAnyUserConfiguredKey(): Boolean {
        return isUserCustomKeySet() || getBackupApiKeys().isNotEmpty() || hasFallbackProvider()
    }

    fun getMaskedApiKey(): String = maskSecret(getApiKey())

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

    private fun persistBackupKeys(keys: List<String>) {
        val arr = JsonArray()
        keys.forEach { arr.add(it) }
        sharedPreferences.edit().putString(KEY_BACKUP_GEMINI_KEYS, arr.toString()).apply()
    }
}
