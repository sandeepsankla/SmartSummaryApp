package com.example.smartsummaryapp.entity

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface SummaryDao {
    @Insert
    suspend fun insert(summary: SummaryEntity)

    @Query("SELECT * FROM summaries")
    suspend fun getAll(): List<SummaryEntity>

    @Query("SELECT * FROM summaries WHERE category = :category")
    suspend fun getByCategory(category: String): List<SummaryEntity>

    // Combined filter
    @Query("SELECT * FROM summaries WHERE category = :category AND language = :language")
    suspend fun getByCategoryAndLanguage(
        category: String,
        language: String
    ): List<SummaryEntity>
}
