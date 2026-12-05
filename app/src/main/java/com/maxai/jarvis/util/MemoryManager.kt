package com.maxai.jarvis.util

import android.content.Context
import android.content.SharedPreferences

object MemoryManager {
    private const val PREFS_NAME = "maxai_memory"

    fun saveUserName(context: Context, name: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("user_name", name).apply()
    }

    fun saveFact(context: Context, relation: String, name: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(relation.lowercase(), name).apply()
    }

    fun resolveRelation(context: Context, relation: String): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(relation.lowercase(), relation) ?: relation
    }

    fun getAllFactsSummary(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val all = prefs.all
        if (all.isEmpty()) return "None"
        return all.map { "${it.key}: ${it.value}" }.joinToString("\n")
    }

    fun clear(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }
}
