package com.example.smartsummaryapp.di

// app/src/main/java/com/yourname/smartsummary/di/AppModule.kt


import android.content.Context
import com.example.smartsummaryapp.OcrHelper
import com.example.smartsummaryapp.TranslationHelper
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)   // App-level singleton
object AppModule {

    @Provides
    @Singleton
    fun provideOcrHelper(): OcrHelper = OcrHelper()

    @Provides
    @Singleton
    fun provideTranslationHelper(
        @ApplicationContext context: Context
    ): TranslationHelper = TranslationHelper(context)
}