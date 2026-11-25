package com.maxai.jarvis.core.security

import android.content.SharedPreferences
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Clean abstraction for Encrypted storage.
 * Developers can use this without worrying about MasterKey or initialization logic.
 */
@Singleton
class SecureStorage @Inject constructor(
    private val encryptedPrefs: SharedPreferences
) {
    /**
     * Persists a sensitive string.
     */
    fun saveSecret(key: String, value: String) {
        encryptedPrefs.edit().putString(key, value).apply()
    }

    /**
     * Retrieves a sensitive string.
     */
    fun getSecret(key: String, defaultValue: String? = null): String? {
        return encryptedPrefs.getString(key, defaultValue)
    }

    /**
     * Persists a sensitive boolean.
     */
    fun saveFlag(key: String, value: Boolean) {
        encryptedPrefs.edit().putBoolean(key, value).apply()
    }

    /**
     * Retrieves a sensitive boolean.
     */
    fun getFlag(key: String, defaultValue: Boolean = false): Boolean {
        return encryptedPrefs.getBoolean(key, defaultValue)
    }

    /**
     * Deletes a specific secret.
     */
    fun removeSecret(key: String) {
        encryptedPrefs.edit().remove(key).apply()
    }

    /**
     * Wipes all secrets.
     */
    fun clearAll() {
        encryptedPrefs.edit().clear().apply()
    }
}
