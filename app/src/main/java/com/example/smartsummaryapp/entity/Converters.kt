package com.example.smartsummaryapp.entity

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class Converters {
    private val gson = Gson()

    @TypeConverter
    fun fromEmbedding(embedding: List<Float>): String {
        return gson.toJson(embedding)
    }

    @TypeConverter
    fun toEmbedding(value: String): List<Float> {
        val type = object : TypeToken<List<Float>>() {}.type
        return gson.fromJson(value, type)
    }
}