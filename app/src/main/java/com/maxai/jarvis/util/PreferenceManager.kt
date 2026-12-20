package com.maxai.jarvis.util

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class PreferenceManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val securePrefs: SharedPreferences
) {
    private val secureRevision = MutableStateFlow(0)

    companion object {
        private val DISCLOSURE_AGREED = booleanPreferencesKey("disclosure_agreed")
        private val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        private val USER_EMAIL = stringPreferencesKey("user_email")
        private val BANNED_PHRASES = stringSetPreferencesKey("banned_phrases")
        private val IS_WAKE_WORD_ENABLED = booleanPreferencesKey("is_wake_word_enabled")
        private val IS_JARVIS_VOICE_ENABLED = booleanPreferencesKey("is_jarvis_voice_enabled")
        private val IS_DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("is_dynamic_color_enabled")
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val PROMPT_VERSION = stringPreferencesKey("prompt_version")
        private val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
        private val LAST_RELEASE_ETAG = stringPreferencesKey("last_release_etag")
        private val CACHED_RELEASE_JSON = stringPreferencesKey("cached_latest_release_json")
        private val READINESS_CHECKLIST_DISMISSED = booleanPreferencesKey("readiness_checklist_dismissed")
        private val LAST_SEEN_EXIT_TIMESTAMP_MS = androidx.datastore.preferences.core.longPreferencesKey("last_seen_exit_timestamp_ms")
        
        // Keys for EncryptedSharedPreferences
        private const val KEY_USER_NAME = "secure_user_name"
        private const val KEY_USER_ADDRESS = "secure_user_address"
        private const val KEY_USER_PASSWORD = "secure_user_password"
        private const val KEY_USER_IMAGE_URI = "secure_user_image_uri"
        private const val KEY_AUTH_ATTEMPTS_PREFIX = "secure_auth_attempts_"
        private const val KEY_AUTH_LAST_MS_PREFIX = "secure_auth_last_ms_"

        private fun hashIdentifier(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
            return digest.take(12).joinToString("") { "%02x".format(it) }
        }
    }

    val isWakeWordEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[IS_WAKE_WORD_ENABLED] ?: false }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_WAKE_WORD_ENABLED] = enabled
        }
    }

    val isJarvisVoiceEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[IS_JARVIS_VOICE_ENABLED] ?: true }

    suspend fun setJarvisVoiceEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_JARVIS_VOICE_ENABLED] = enabled
        }
    }

    val isDynamicColorEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[IS_DYNAMIC_COLOR_ENABLED] ?: false }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_DYNAMIC_COLOR_ENABLED] = enabled
        }
    }

    val themeMode: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[THEME_MODE] ?: "SYSTEM" }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[THEME_MODE] = mode
        }
    }

    val promptVersion: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[PROMPT_VERSION] ?: "VERSION_A_VERBOSE" }

    suspend fun setPromptVersion(versionName: String) {
        context.dataStore.edit { preferences ->
            preferences[PROMPT_VERSION] = versionName
        }
    }

    val skippedUpdateTag: Flow<String?> = context.dataStore.data
        .map { preferences -> preferences[SKIPPED_UPDATE_TAG] }

    suspend fun setSkippedUpdateTag(tag: String?) {
        context.dataStore.edit { preferences ->
            if (tag.isNullOrBlank()) {
                preferences.remove(SKIPPED_UPDATE_TAG)
            } else {
                preferences[SKIPPED_UPDATE_TAG] = tag
            }
        }
    }

    suspend fun getLastReleaseEtag(): String? {
        return context.dataStore.data.first()[LAST_RELEASE_ETAG]
    }

    suspend fun getCachedReleaseJson(): String? {
        return context.dataStore.data.first()[CACHED_RELEASE_JSON]
    }

    suspend fun saveReleaseCache(etag: String?, releaseJson: String) {
        context.dataStore.edit { preferences ->
            if (!etag.isNullOrBlank()) {
                preferences[LAST_RELEASE_ETAG] = etag
            }
            preferences[CACHED_RELEASE_JSON] = releaseJson
        }
    }

    val bannedPhrases: Flow<Set<String>> = context.dataStore.data
        .map { preferences -> preferences[BANNED_PHRASES] ?: emptySet() }

    suspend fun addBannedPhrase(phrase: String) {
        context.dataStore.edit { preferences ->
            val current = preferences[BANNED_PHRASES] ?: emptySet()
            preferences[BANNED_PHRASES] = current + phrase
        }
    }

    val isDisclosureAgreed: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[DISCLOSURE_AGREED] ?: false
        }

    val isReadinessChecklistDismissed: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[READINESS_CHECKLIST_DISMISSED] ?: false
        }

    suspend fun setReadinessChecklistDismissed(dismissed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[READINESS_CHECKLIST_DISMISSED] = dismissed
        }
    }

    val isLoggedIn: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[IS_LOGGED_IN] ?: false
        }

    val userEmail: Flow<String?> = context.dataStore.data
        .map { preferences -> preferences[USER_EMAIL] }

    // Sensitive data from EncryptedSharedPreferences synchronized with reactive revision counter
    val userName: Flow<String?> = combine(context.dataStore.data, secureRevision) { _, _ ->
        securePrefs.getString(KEY_USER_NAME, null)
    }
    val userAddress: Flow<String?> = combine(context.dataStore.data, secureRevision) { _, _ ->
        securePrefs.getString(KEY_USER_ADDRESS, null)
    }
    val userImageUri: Flow<String?> = combine(context.dataStore.data, secureRevision) { _, _ ->
        securePrefs.getString(KEY_USER_IMAGE_URI, null)
    }
    val savedPassword: Flow<String?> = combine(context.dataStore.data, secureRevision) { _, _ ->
        securePrefs.getString(KEY_USER_PASSWORD, null)
    }

    suspend fun setDisclosureAgreed(agreed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[DISCLOSURE_AGREED] = agreed
        }
    }

    suspend fun signupUser(name: String, email: String, pass: String, address: String? = null) {
        withContext(Dispatchers.IO) {
            securePrefs.edit().apply {
                putString(KEY_USER_NAME, name)
                putString(KEY_USER_PASSWORD, pass)
                address?.let { putString(KEY_USER_ADDRESS, it) }
                commit()
            }
        }
        secureRevision.update { it + 1 }
        context.dataStore.edit { preferences ->
            preferences[USER_EMAIL] = email
            preferences[IS_LOGGED_IN] = true
        }
    }

    suspend fun updatePersonalDetails(name: String? = null, email: String? = null, address: String? = null) {
        withContext(Dispatchers.IO) {
            securePrefs.edit().apply {
                name?.let { putString(KEY_USER_NAME, it) }
                address?.let { putString(KEY_USER_ADDRESS, it) }
                commit()
            }
        }
        secureRevision.update { it + 1 }
        if (email != null) {
            context.dataStore.edit { preferences ->
                preferences[USER_EMAIL] = email
            }
        }
    }

    suspend fun updateProfileImage(uri: String?) {
        withContext(Dispatchers.IO) {
            securePrefs.edit().apply {
                if (uri != null) putString(KEY_USER_IMAGE_URI, uri)
                else remove(KEY_USER_IMAGE_URI)
                commit()
            }
        }
        secureRevision.update { it + 1 }
    }

    suspend fun setLoggedIn(loggedIn: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_LOGGED_IN] = loggedIn
        }
    }

    suspend fun setActiveUser(email: String, name: String? = null) {
        if (name != null) {
            withContext(Dispatchers.IO) {
                securePrefs.edit().putString(KEY_USER_NAME, name).commit()
            }
            secureRevision.update { it + 1 }
        }
        context.dataStore.edit { preferences ->
            preferences[USER_EMAIL] = email
            preferences[IS_LOGGED_IN] = true
        }
    }

    fun getAuthFailedAttempts(normalizedEmail: String): Int {
        val key = "$KEY_AUTH_ATTEMPTS_PREFIX${hashIdentifier(normalizedEmail)}"
        return runCatching { securePrefs.getInt(key, 0) }.getOrDefault(0)
    }

    fun getAuthLastAttemptMs(normalizedEmail: String): Long {
        val key = "$KEY_AUTH_LAST_MS_PREFIX${hashIdentifier(normalizedEmail)}"
        return runCatching { securePrefs.getLong(key, 0L) }.getOrDefault(0L)
    }

    fun recordAuthFailure(normalizedEmail: String, attempts: Int, timestampMs: Long) {
        val id = hashIdentifier(normalizedEmail)
        runCatching {
            securePrefs.edit()
                .putInt("$KEY_AUTH_ATTEMPTS_PREFIX$id", attempts)
                .putLong("$KEY_AUTH_LAST_MS_PREFIX$id", timestampMs)
                .commit()
        }
    }

    fun clearAuthFailures(normalizedEmail: String) {
        val id = hashIdentifier(normalizedEmail)
        runCatching {
            securePrefs.edit()
                .remove("$KEY_AUTH_ATTEMPTS_PREFIX$id")
                .remove("$KEY_AUTH_LAST_MS_PREFIX$id")
                .commit()
        }
    }

    val lastSeenExitTimestampMs: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[LAST_SEEN_EXIT_TIMESTAMP_MS] ?: 0L
    }

    suspend fun setLastSeenExitTimestampMs(timestampMs: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_SEEN_EXIT_TIMESTAMP_MS] = timestampMs
        }
    }

    suspend fun clearAllData() {
        withContext(Dispatchers.IO) {
            securePrefs.edit().clear().commit()
        }
        secureRevision.update { it + 1 }
        context.dataStore.edit { preferences ->
            preferences.clear()
        }
    }
}
