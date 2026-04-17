plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    id("com.google.dagger.hilt.android")   // Hilt
    id("kotlin-kapt")

}

android {
    namespace = "com.example.smartsummaryapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.smartsummaryapp"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        viewBinding = true   // ← yeh add karo
    }

    kapt {
        correctErrorTypes = true
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")

    // ── Core Android ──────────────────────────────────────
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.activity:activity-ktx:1.8.2")
    implementation("androidx.fragment:fragment-ktx:1.6.2")
// ── Material Design ───────────────────────────────────
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
// ── Lifecycle (ViewModel + LiveData) ──────────────────
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
// ── Coroutines ────────────────────────────────────────
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
// ── CameraX ───────────────────────────────────────────
    implementation("androidx.camera:camera-core:1.3.1")
    implementation("androidx.camera:camera-camera2:1.3.1")
    implementation("androidx.camera:camera-lifecycle:1.3.1")
    implementation("androidx.camera:camera-view:1.3.1")
// ── ML Kit GenAI — Summarization (Gemini Nano) ────────
    implementation("com.google.mlkit:genai-summarization:1.0.0-beta1")
// ── ML Kit Classic — OCR (Text Recognition) ──────────
// Latin script (English) — bundled (no internet needed)
    implementation("com.google.mlkit:text-recognition:16.0.1")
// Hindi/Devanagari support bhi chahiye? Uncomment karo:
// implementation 'com.google.mlkit:text-recognition-devanagari:16.0.1'
// ── ML Kit Classic — Translation ──────────────────────
    implementation("com.google.mlkit:translate:17.0.3")
// ── ML Kit Classic — Language Identification ──────────
    implementation("com.google.mlkit:language-id:17.0.6")
        // Photo rotation fix ke liye — NAYA ADD KARO
        implementation("androidx.exifinterface:exifinterface:1.3.7")

    implementation("com.google.dagger:hilt-android:2.51.1")
    kapt("com.google.dagger:hilt-compiler:2.51.1")


    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}