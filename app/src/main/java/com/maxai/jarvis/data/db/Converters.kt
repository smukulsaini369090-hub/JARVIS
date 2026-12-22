package com.maxai.jarvis.data.db

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.maxai.jarvis.data.model.CustomStep
import timber.log.Timber
import java.lang.reflect.Type

class Converters {
    companion object {
        private val gson: Gson = Gson()
        private val customStepListType: Type = object : TypeToken<List<CustomStep>?>() {}.type
    }

    @TypeConverter
    fun fromCustomStepList(value: List<CustomStep>?): String? {
        if (value == null) return null
        return gson.toJson(value)
    }

    @TypeConverter
    fun toCustomStepList(value: String?): List<CustomStep>? {
        if (value.isNullOrBlank()) return null
        return runCatching {
            gson.fromJson<List<CustomStep>?>(value, customStepListType)
        }.onFailure { error ->
            Timber.w(error, "Corrupt CustomStep JSON; returning empty list")
        }.getOrElse { emptyList() }
    }
}
