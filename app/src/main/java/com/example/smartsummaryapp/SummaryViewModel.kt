package com.example.smartsummaryapp

import androidx.lifecycle.ViewModel
import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import android.graphics.Bitmap
import android.util.Log
import com.example.smartsummaryapp.model.SummarySource
import com.example.smartsummaryapp.model.SummaryState
import com.example.smartsummaryapp.repo.SummaryChunk
import com.example.smartsummaryapp.repo.SummaryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers



sealed class SummaryUiState {
    object Idle : SummaryUiState()
    data class Loading(val message: String) : SummaryUiState()
    data class Streaming(val partialText: String) : SummaryUiState()
    data class Success(val summary: String) : SummaryUiState()
    data class Error(val message: String) : SummaryUiState()
}

// ─────────────────────────────────────────────────────────
// Bullet count — UI se choose hoga
// ─────────────────────────────────────────────────────────
enum class BulletCount { ONE, TWO, THREE }

// app/src/main/java/com/yourname/smartsummary/SummaryViewModel.kt




@HiltViewModel
class SummaryViewModel @Inject constructor(
    private val repository: SummaryRepository,
    private val ocrHelper: OcrHelper,           // Step 3.2 mein banega
    private val translationHelper: TranslationHelper  // Step 3.3 mein banega
) : ViewModel() {

    companion object {
        private const val TAG = "SummaryViewModel"
    }

    // ── State Flows ───────────────────────────────────────────────────

    /**
     * UI state — MainActivity yahan observe karega.
     * MutableStateFlow private rakho, asStateFlow() expose karo.
     */
    private val _summaryState = MutableStateFlow<SummaryState>(SummaryState.Idle)
    val summaryState: StateFlow<SummaryState> = _summaryState.asStateFlow()

    /**
     * OCR se extract hua text — TextInputLayout mein dikhane ke liye.
     * User edit bhi kar sakta hai isse.
     */
    private val _extractedText = MutableStateFlow("")
    val extractedText: StateFlow<String> = _extractedText.asStateFlow()

    /**
     * On-device summarization available hai ya nahi.
     * UI mein badge dikhane ke liye (On-Device / API).
     */
    private val _isOnDeviceAvailable = MutableStateFlow(false)
    val isOnDeviceAvailable: StateFlow<Boolean> = _isOnDeviceAvailable.asStateFlow()

    // ── Init ──────────────────────────────────────────────────────────

    init {
        checkOnDeviceSupport()
    }

    // ── Feature Check ─────────────────────────────────────────────────

    /**
     * ViewModel start hote hi check karo — Gemini Nano available hai ya nahi.
     * Result ke basis pe UI mein "On-Device" / "Cloud" badge dikhao.
     */
    private fun checkOnDeviceSupport() {
        viewModelScope.launch {
            _summaryState.value = SummaryState.CheckingFeature

            val available = repository.isOnDeviceSummarizationAvailable()
            _isOnDeviceAvailable.value = available


            Log.d(TAG, "On-device summarization: $available")
            _summaryState.value = SummaryState.Idle
        }
    }

    // ── Text Input Flow ───────────────────────────────────────────────

    /**
     * User ne manually text type kiya aur Summarize dabaya.
     * Direct summarization — OCR/Translation skip.
     */
    fun summarizeText(inputText: String) {
        if (inputText.isBlank()) {
            _summaryState.value = SummaryState.Error(
                "Pehle kuch text likho ya camera se scan karo"
            )
            return
        }

        viewModelScope.launch {
            runSummarization(
                text = inputText,
                originalText = inputText,
                detectedLanguage = "en",
                wasTranslated = false
            )
        }
    }

    // ── Camera / OCR Flow ─────────────────────────────────────────────

    /**
     * Camera se Bitmap aaya — OCR → Translation → Summarize pipeline.
     * CameraFragment yeh call karta hai.
     */
    fun processImageWithOcr(bitmap: Bitmap) {
        viewModelScope.launch {
            try {
                // Step 1: OCR — image se text nikalo
                _summaryState.value = SummaryState.Loading("Text extract ho raha hai...")
                val extractedText = ocrHelper.extractText(bitmap)

                if (extractedText.isBlank()) {
                    _summaryState.value = SummaryState.Error(
                        "Image mein koi text nahi mila. " +
                                "Clear aur bright image lo."
                    )
                    return@launch
                }

                // Extracted text UI mein dikhao (user edit kar sake)
                _extractedText.value = extractedText
                Log.d(TAG, "OCR extracted: ${extractedText.take(100)}...")

                // Step 2: Language detect + translate if needed
                _summaryState.value = SummaryState.Loading("Language detect ho rahi hai...")

                val (translatedText, detectedLang, wasTranslated) =     translationHelper.detectAndTranslate(extractedText)
                Log.d(TAG, "Language: $detectedLang, translated: $wasTranslated")

                // Step 3: Summarize
                runSummarization(
                    text = translatedText,
                    originalText = extractedText,
                    detectedLanguage = detectedLang,
                    wasTranslated = wasTranslated
                )

            } catch (e: Exception) {
                Log.e(TAG, "OCR pipeline failed", e)
                _summaryState.value = SummaryState.Error(
                    "Processing mein error: ${e.message}"
                )
            }
        }
    }

    // ── Core Summarization ────────────────────────────────────────────

    /**
     * Actual summarization — Repository se Flow collect karo.
     * Loading state mein partial text update karte rehte hain (streaming feel).
     */
    private suspend fun runSummarization(
        text: String,
        originalText: String,
        detectedLanguage: String,
        wasTranslated: Boolean
    ) {
        _summaryState.value = SummaryState.Loading()

        var summarySource = SummarySource.API_FALLBACK
        val partialText = StringBuilder()

        try {
            repository.summarize(
                text = text,
                useOnDevice = _isOnDeviceAvailable.value
            ).collect { chunk ->

                when (chunk) {
                    is SummaryChunk.Started -> {
                        summarySource = chunk.source
                        _summaryState.value = SummaryState.Loading("Summary ban rahi hai...")
                    }

                    is SummaryChunk.Token -> {
                        // Streaming — partial text show karo
                        partialText.append(chunk.text)
                        _summaryState.value = SummaryState.Loading(
                            partialText.toString()
                        )
                    }

                    is SummaryChunk.Complete -> {
                        // Final summary
                        _summaryState.value = SummaryState.Success(
                            summary = chunk.text,
                            originalText = originalText,
                            detectedLanguage = detectedLanguage,
                            wasTranslated = wasTranslated,
                            source = summarySource
                        )
                    }

                    is SummaryChunk.Error -> {
                        _summaryState.value = SummaryState.Error(chunk.message)
                    }
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Summarization failed", e)
            _summaryState.value = SummaryState.Error(
                "Summary nahi ban saki: ${e.message}"
            )
        }
    }

    // ── Utility Functions ─────────────────────────────────────────────

    /** State reset karo — new input ke liye */
    fun resetState() {
        _summaryState.value = SummaryState.Idle
        _extractedText.value = ""
    }

    /** Extracted text update karo (user ne edit kiya) */
    fun updateExtractedText(text: String) {
        _extractedText.value = text
    }
}
