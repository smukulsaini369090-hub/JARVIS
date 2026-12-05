package com.maxai.jarvis.util

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class PreferenceManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val securePrefs: SharedPreferences
) {

    companion object {
        private val DISCLOSURE_AGREED = booleanPreferencesKey("disclosure_agreed")
        private val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        private val USER_EMAIL = stringPreferencesKey("user_email")
        private val BANNED_PHRASES = stringSetPreferencesKey("banned_phrases")
        private val IS_WAKE_WORD_ENABLED = booleanPreferencesKey("is_wake_word_enabled")
        private val IS_JARVIS_VOICE_ENABLED = booleanPreferencesKey("is_jarvis_voice_enabled")
        private val IS_DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("is_dynamic_color_enabled")
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        
        // Keys for EncryptedSharedPreferences
        private const val KEY_USER_NAME = "secure_user_name"
        private const val KEY_USER_ADDRESS = "secure_user_address"
        private const val KEY_USER_PASSWORD = "secure_user_password"
        private const val KEY_USER_IMAGE_URI = "secure_user_image_uri"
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

    val isLoggedIn: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[IS_LOGGED_IN] ?: false
        }

    val userEmail: Flow<String?> = context.dataStore.data
        .map { preferences -> preferences[USER_EMAIL] }

    // Sensitive data from EncryptedSharedPreferences
    val userName: Flow<String?> = context.dataStore.data.map { securePrefs.getString(KEY_USER_NAME, null) }
    val userAddress: Flow<String?> = context.dataStore.data.map { securePrefs.getString(KEY_USER_ADDRESS, null) }
    val userImageUri: Flow<String?> = context.dataStore.data.map { securePrefs.getString(KEY_USER_IMAGE_URI, null) }
    val savedPassword: Flow<String?> = context.dataStore.data.map { securePrefs.getString(KEY_USER_PASSWORD, null) }

    suspend fun setDisclosureAgreed(agreed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[DISCLOSURE_AGREED] = agreed
        }
    }

    suspend fun signupUser(name: String, email: String, pass: String, address: String? = null) {
        context.dataStore.edit { preferences ->
            preferences[USER_EMAIL] = email
            preferences[IS_LOGGED_IN] = true
        }
        securePrefs.edit().apply {
            putString(KEY_USER_NAME, name)
            putString(KEY_USER_PASSWORD, pass)
            address?.let { putString(KEY_USER_ADDRESS, it) }
            apply()
        }
    }

    suspend fun updatePersonalDetails(name: String? = null, email: String? = null, address: String? = null) {
        context.dataStore.edit { preferences ->
            email?.let { preferences[USER_EMAIL] = it }
        }
        securePrefs.edit().apply {
            name?.let { putString(KEY_USER_NAME, it) }
            address?.let { putString(KEY_USER_ADDRESS, it) }
            apply()
        }
    }

    suspend fun updateProfileImage(uri: String?) {
        securePrefs.edit().apply {
            if (uri != null) putString(KEY_USER_IMAGE_URI, uri)
            else remove(KEY_USER_IMAGE_URI)
            apply()
        }
    }

    suspend fun setLoggedIn(loggedIn: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_LOGGED_IN] = loggedIn
        }
    }

    suspend fun setActiveUser(email: String, name: String? = null) {
        context.dataStore.edit { preferences ->
            preferences[USER_EMAIL] = email
            preferences[IS_LOGGED_IN] = true
        }
        name?.let {
            securePrefs.edit().putString(KEY_USER_NAME, it).apply()
        }
    }

    suspend fun clearAllData() {
        context.dataStore.edit { preferences ->
            preferences.clear()
        }
        securePrefs.edit().clear().commit()
    }
}
