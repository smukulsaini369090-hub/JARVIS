package com.maxai.jarvis.data.db

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.maxai.jarvis.data.model.CustomStep

class Converters {
    @TypeConverter
    fun fromCustomStepList(value: List<CustomStep>?): String? {
        return Gson().toJson(value)
    }

    @TypeConverter
    fun toCustomStepList(value: String?): List<CustomStep>? {
        val listType = object : TypeToken<List<CustomStep>?>() {}.type
        return Gson().fromJson(value, listType)
    }
}
