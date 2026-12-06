package com.maxai.jarvis.util

import android.content.Context
import android.content.SharedPreferences
import com.maxai.jarvis.di.createResilientEncryptedPrefs

object MemoryManager {
    private const val LEGACY_PREFS_NAME = "maxai_memory"
    private const val SECURE_PREFS_NAME = "maxai_memory_secure"
    private val prefsLock = Any()

    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    private fun securePrefs(context: Context): SharedPreferences {
        cachedPrefs?.let { return it }
        return synchronized(prefsLock) {
            cachedPrefs?.let { return it }
            val appContext = context.applicationContext ?: context
            val encrypted = createResilientEncryptedPrefs(appContext, SECURE_PREFS_NAME)
            val legacy = appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            val legacyEntries = legacy.all
            if (legacyEntries.isNotEmpty()) {
                val editor = encrypted.edit()
                legacyEntries.forEach { (k, v) ->
                    if (v is String && !encrypted.contains(k)) {
                        editor.putString(k, v)
                    }
                }
                if (editor.commit()) {
                    appContext.deleteSharedPreferences(LEGACY_PREFS_NAME)
                }
            }
            cachedPrefs = encrypted
            encrypted
        }
    }

    fun saveUserName(context: Context, name: String) {
        securePrefs(context).edit().putString("user_name", name).apply()
    }

    fun saveFact(context: Context, relation: String, name: String) {
        securePrefs(context).edit().putString(relation.lowercase(), name).apply()
    }

    fun resolveRelation(context: Context, relation: String): String {
        return securePrefs(context).getString(relation.lowercase(), relation) ?: relation
    }

    fun getAllFactsSummary(context: Context): String {
        val all = securePrefs(context).all
        if (all.isEmpty()) return "None"
        return all.map { "${it.key}: ${it.value}" }.joinToString("\n")
    }

    fun clear(context: Context) {
        synchronized(prefsLock) {
            securePrefs(context).edit().clear().commit()
            val appContext = context.applicationContext ?: context
            appContext.deleteSharedPreferences(LEGACY_PREFS_NAME)
        }
    }
}
