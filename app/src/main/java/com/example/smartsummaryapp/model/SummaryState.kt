package com.example.smartsummaryapp.model

// app/src/main/java/com/yourname/smartsummary/model/SummaryState.kt

/**
 * Sealed class — ViewModel se UI tak data bhejne ke liye.
 * StateFlow isko emit karega, MainActivity collect karega.
 */
sealed class SummaryState {

    // Kuch nahi hua abhi — initial state
    object Idle : SummaryState()

    // Model download/check chal raha hai
    object CheckingFeature : SummaryState()

    // Model download ho raha hai (0-100 progress)
    data class Downloading(val progress: Int) : SummaryState()

    // Summarization chal rahi hai — streaming tokens aate hain
    // partialText = abhi tak jo aaya hai (streaming ke liye)
    data class Loading(val partialText: String = "") : SummaryState()

    // Success — final summary
    data class Success(
        val summary: String,
        val originalText: String,
        val detectedLanguage: String = "en",
        val wasTranslated: Boolean = false,
        val source: SummarySource = SummarySource.ON_DEVICE
    ) : SummaryState()

    // Error
    data class Error(val message: String) : SummaryState()
}

enum class SummarySource {
    ON_DEVICE,   // Gemini Nano (Pixel 8+)
    API_FALLBACK // Anthropic API
}