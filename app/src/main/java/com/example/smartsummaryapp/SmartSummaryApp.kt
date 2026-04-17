package com.example.smartsummaryapp

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

///import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp   // ← yeh annotation Hilt ka code generate karta hai
class SmartSummaryApp : Application()
// body empty rakh sakte ho abhi — Hilt annotation kaafi hai