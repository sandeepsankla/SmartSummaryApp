package com.example.smartsummaryapp.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "summaries",
    indices = [
        Index(value = ["category"]),
        Index(value = ["language"]),
        Index(value = ["category", "language"])
    ]
)
data class SummaryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val text: String,
    val embedding: String,
    val category: String,   // "transport", "food", "weather", "general"
    val language: String,   // "en", "hi"
    val createdAt: Long = System.currentTimeMillis()
)