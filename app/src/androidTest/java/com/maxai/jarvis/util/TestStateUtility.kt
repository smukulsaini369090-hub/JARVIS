package com.maxai.jarvis.util

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking

object TestStateUtility {

    fun getPreferenceManager(context: Context): PreferenceManager {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val securePrefs = EncryptedSharedPreferences.create(
            context,
            "maxai_secure_prefs_test",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        return PreferenceManager(context, securePrefs)
    }

    /**
     * Programmatically seeds the DataStore to bypass Disclosure and Login screens.
     */
    fun seedLoggedInState() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceManager = getPreferenceManager(context)
        runBlocking {
            preferenceManager.setDisclosureAgreed(true)
            preferenceManager.signupUser("Stress Test User", "chaos@maxai.com", "chaos123")
            preferenceManager.setLoggedIn(true)
        }
    }

    /**
     * Clears all app data for a fresh start.
     */
    fun clearAllData() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceManager = getPreferenceManager(context)
        runBlocking {
            preferenceManager.clearAllData()
        }
    }
}
