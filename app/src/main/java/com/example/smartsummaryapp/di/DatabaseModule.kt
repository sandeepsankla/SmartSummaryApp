package com.example.smartsummaryapp.di

import android.content.Context
import androidx.room.Room
import com.example.smartsummaryapp.db.SummaryDatabase
import com.example.smartsummaryapp.entity.SummaryDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton


@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SummaryDatabase {
        return Room.databaseBuilder(
            context,
            SummaryDatabase::class.java,
            "summary_db"
        ).fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideDao(db: SummaryDatabase): SummaryDao {
        return db.summaryDao()
    }
}