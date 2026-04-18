package com.example.smartsummaryapp.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.smartsummaryapp.entity.Converters
import com.example.smartsummaryapp.entity.SummaryDao
import com.example.smartsummaryapp.entity.SummaryEntity

@Database(entities = [SummaryEntity::class], version = 1)
@TypeConverters(Converters::class)
abstract class SummaryDatabase : RoomDatabase() {
    abstract fun summaryDao(): SummaryDao

    companion object {
        fun build(context: Context) = Room.databaseBuilder(
            context,
            SummaryDatabase::class.java,
            "summary_db"
        )
            .fallbackToDestructiveMigration() // dev mode mein theek hai
            .build()
    }
}