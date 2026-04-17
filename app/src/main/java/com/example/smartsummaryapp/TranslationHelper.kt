package com.example.smartsummaryapp


import android.content.Context
import android.util.Log
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranslationHelper @Inject constructor(
    private val context: Context
) {

    companion object {
        private const val TAG = "TranslationHelper"

        // ML Kit ki confidence — isse kam pe "und" (undetermined) return hota hai
        // 0.5 default hai, hum thoda strict rakhte hain
        private const val LANG_CONFIDENCE_THRESHOLD = 0.6f

        // Agar detect nahi hua toh ML Kit yeh return karta hai
        private const val UNDETERMINED = "und"

        // Kitne chars ke baad translation karo
        // Bahut chhote text pe lang detection unreliable hoti hai
        private const val MIN_CHARS_FOR_DETECTION = 10
    }

    // ── Language Identifier ───────────────────────────────────────────

    /**
     * LanguageIdentifier — on-device model, ~30KB, already bundled.
     * Koi download nahi chahiye.
     *
     * confidenceThreshold = 0.6f matlab:
     * "agar 60% se zyada sure nahi hain toh 'und' return karo"
     */
    private val languageIdentifier = LanguageIdentification.getClient(
        LanguageIdentificationOptions.Builder()
            .setConfidenceThreshold(LANG_CONFIDENCE_THRESHOLD)
            .build()
    )

    // Translator cache — baar baar naya instance banana expensive hai
    // Key = "hi-en", "fr-en" etc.
    private val translatorCache = mutableMapOf<String, com.google.mlkit.nl.translate.Translator>()

    // ── Main Public Function ──────────────────────────────────────────

    /**
     * Text ka language detect karo.
     * Agar English nahi hai → translate karo.
     * Agar English hai → as-is return karo.
     *
     * @param text  OCR se aaya hua raw text
     * @return      Triple(translatedText, detectedLangCode, wasTranslated)
     *
     * Usage in ViewModel:
     * val (finalText, lang, translated) = translationHelper.detectAndTranslate(text)
     */
    suspend fun detectAndTranslate(text: String): Triple<String, String, Boolean> {

        // Edge case: bahut chhota text
        if (text.trim().length < MIN_CHARS_FOR_DETECTION) {
            Log.d(TAG, "Text too short for detection, skipping")
            return Triple(text, "en", false)
        }

        return try {
            // Step 1: Language detect karo
            val detectedLang = detectLanguage(text)
            Log.d(TAG, "Detected language: $detectedLang")

            when {
                // Case 1: Detect nahi hua — as-is return karo
                detectedLang == UNDETERMINED -> {
                    Log.w(TAG, "Language undetermined, using text as-is")
                    Triple(text, UNDETERMINED, false)
                }

                // Case 2: Already English — kuch mat karo
                detectedLang == TranslateLanguage.ENGLISH -> {
                    Log.d(TAG, "Text is already English")
                    Triple(text, detectedLang, false)
                }

                // Case 3: Aur language — translate karo
                else -> {
                    Log.d(TAG, "Translating from $detectedLang to English")
                    val translated = translateToEnglish(text, detectedLang)
                    Triple(translated, detectedLang, true)
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "detectAndTranslate failed", e)
            // Fail gracefully — original text return karo
            Triple(text, "unknown", false)
        }
    }

    /**
     * Sirf language detect karo — translate mat karo.
     * UI mein badge dikhane ke liye useful.
     *
     * @return BCP-47 language code e.g. "hi", "fr", "en"
     *         ya "und" agar detect nahi hua
     */
    suspend fun detectLanguage(text: String): String {
        return try {
            val langCode = languageIdentifier
                .identifyLanguage(text)
                .await()

            Log.d(TAG, "Raw detected lang: $langCode")
            langCode

        } catch (e: Exception) {
            Log.e(TAG, "Language detection failed", e)
            UNDETERMINED
        }
    }

    /**
     * Top possible languages return karo with confidence scores.
     * Debugging ke liye useful — UI mein bhi dikh sakta hai.
     *
     * @return List of Pair(languageCode, confidence) sorted by confidence desc
     */
    suspend fun detectLanguageWithConfidence(
        text: String
    ): List<Pair<String, Float>> {
        return try {
            val identifiedLanguages = languageIdentifier
                .identifyPossibleLanguages(text)
                .await()

            identifiedLanguages
                .map { Pair(it.languageTag, it.confidence) }
                .sortedByDescending { it.second }
                .also { langs ->
                    Log.d(TAG, "Possible languages: ${
                        langs.joinToString { "${it.first}:${it.second}" }
                    }")
                }

        } catch (e: Exception) {
            Log.e(TAG, "Multi-language detection failed", e)
            emptyList()
        }
    }

    // ── Translation ───────────────────────────────────────────────────

    /**
     * Kisi bhi language se English mein translate karo.
     * Model pehli baar download hoga (~15-30MB per language).
     *
     * @param text      Translate karna hai yeh
     * @param sourceLang BCP-47 code e.g. "hi", "fr", "de"
     * @return          Translated English text
     */
    suspend fun translateToEnglish(
        text: String,
        sourceLang: String
    ): String {

        // ML Kit supported language check
        val resolvedLang = resolveToMlKitLanguage(sourceLang)
            ?: run {
                Log.w(TAG, "Language $sourceLang not supported by ML Kit Translate")
                return text  // Original return karo
            }

        return try {
            val translator = getOrCreateTranslator(
                source = resolvedLang,
                target = TranslateLanguage.ENGLISH
            )

            // Model download + translate
            ensureModelDownloaded(translator, sourceLang)

            val result = translator.translate(text).await()
            Log.d(TAG, "Translation complete: ${result.take(50)}...")
            result

        } catch (e: Exception) {
            Log.e(TAG, "Translation failed for lang $sourceLang", e)
            throw TranslationException(
                "Translation failed ($sourceLang → en): ${e.message}", e
            )
        }
    }

    // ── Model Download Handling ───────────────────────────────────────

    /**
     * Model download karo agar nahi hai.
     *
     * ML Kit automatically check karta hai — agar model hai toh skip,
     * nahi hai toh download.
     *
     * downloadModelIfNeeded() = WiFi + cellular dono pe download
     * downloadModelIfNeeded(conditions) = sirf WiFi pe download (battery safe)
     */
    private suspend fun ensureModelDownloaded(
        translator: com.google.mlkit.nl.translate.Translator,
        langCode: String
    ) {
        try {
            Log.d(TAG, "Checking/downloading model for: $langCode")

            // DownloadConditions — WiFi only for large models
            val conditions = com.google.mlkit.common.model.DownloadConditions.Builder()
                .requireWifi()   // WiFi pe hi download karo — data bachao
                .build()

            translator.downloadModelIfNeeded(conditions).await()
            Log.d(TAG, "Model ready for: $langCode")

        } catch (e: Exception) {
            // WiFi nahi hai? Bina condition ke try karo
            Log.w(TAG, "WiFi download failed, trying without conditions: ${e.message}")
            try {
                translator.downloadModelIfNeeded().await()
            } catch (e2: Exception) {
                Log.e(TAG, "Model download completely failed", e2)
                throw TranslationException(
                    "Translation model download nahi hua. " +
                            "Internet connection check karo.", e2
                )
            }
        }
    }

    /**
     * Pehle se bana hua Translator return karo ya naya banao.
     * Memory efficient — ek hi language pair ke liye ek instance.
     */
    private fun getOrCreateTranslator(
        source: String,
        target: String
    ): com.google.mlkit.nl.translate.Translator {

        val cacheKey = "$source-$target"

        return translatorCache.getOrPut(cacheKey) {
            Log.d(TAG, "Creating new translator: $cacheKey")

            val options = TranslatorOptions.Builder()
                .setSourceLanguage(source)
                .setTargetLanguage(target)
                .build()

            Translation.getClient(options)
        }
    }

    // ── Language Code Mapping ─────────────────────────────────────────

    /**
     * BCP-47 code → ML Kit TranslateLanguage constant.
     *
     * ML Kit LanguageId aur ML Kit Translate alag-alag codes use karte hain.
     * LanguageId = BCP-47 ("hi", "zh", "pt")
     * Translate = TranslateLanguage.HINDI, TranslateLanguage.CHINESE etc.
     *
     * Yeh mapping dono ko bridge karta hai.
     * null return = language ML Kit Translate mein supported nahi
     */
    private fun resolveToMlKitLanguage(bcp47Code: String): String? {
        return when (bcp47Code.lowercase().take(2)) {
            "af" -> TranslateLanguage.AFRIKAANS
            "ar" -> TranslateLanguage.ARABIC
            "be" -> TranslateLanguage.BELARUSIAN
            "bg" -> TranslateLanguage.BULGARIAN
            "bn" -> TranslateLanguage.BENGALI
            "ca" -> TranslateLanguage.CATALAN
            "cs" -> TranslateLanguage.CZECH
            "cy" -> TranslateLanguage.WELSH
            "da" -> TranslateLanguage.DANISH
            "de" -> TranslateLanguage.GERMAN
            "el" -> TranslateLanguage.GREEK
            "en" -> TranslateLanguage.ENGLISH
            "eo" -> TranslateLanguage.ESPERANTO
            "es" -> TranslateLanguage.SPANISH
            "et" -> TranslateLanguage.ESTONIAN
            "fa" -> TranslateLanguage.PERSIAN
            "fi" -> TranslateLanguage.FINNISH
            "fr" -> TranslateLanguage.FRENCH
            "ga" -> TranslateLanguage.IRISH
            "gl" -> TranslateLanguage.GALICIAN
            "gu" -> TranslateLanguage.GUJARATI
            "he" -> TranslateLanguage.HEBREW
            "hi" -> TranslateLanguage.HINDI
            "hr" -> TranslateLanguage.CROATIAN
            "ht" -> TranslateLanguage.HAITIAN_CREOLE
            "hu" -> TranslateLanguage.HUNGARIAN
            "id" -> TranslateLanguage.INDONESIAN
            "is" -> TranslateLanguage.ICELANDIC
            "it" -> TranslateLanguage.ITALIAN
            "ja" -> TranslateLanguage.JAPANESE
            "ka" -> TranslateLanguage.GEORGIAN
            "kn" -> TranslateLanguage.KANNADA
            "ko" -> TranslateLanguage.KOREAN
            "lt" -> TranslateLanguage.LITHUANIAN
            "lv" -> TranslateLanguage.LATVIAN
            "mk" -> TranslateLanguage.MACEDONIAN
            "mr" -> TranslateLanguage.MARATHI
            "ms" -> TranslateLanguage.MALAY
            "mt" -> TranslateLanguage.MALTESE
            "nl" -> TranslateLanguage.DUTCH
            "no" -> TranslateLanguage.NORWEGIAN
            "pl" -> TranslateLanguage.POLISH
            "pt" -> TranslateLanguage.PORTUGUESE
            "ro" -> TranslateLanguage.ROMANIAN
            "ru" -> TranslateLanguage.RUSSIAN
            "sk" -> TranslateLanguage.SLOVAK
            "sl" -> TranslateLanguage.SLOVENIAN
            "sq" -> TranslateLanguage.ALBANIAN
            "sv" -> TranslateLanguage.SWEDISH
            "sw" -> TranslateLanguage.SWAHILI
            "ta" -> TranslateLanguage.TAMIL
            "te" -> TranslateLanguage.TELUGU
            "th" -> TranslateLanguage.THAI
            "tl" -> TranslateLanguage.TAGALOG
            "tr" -> TranslateLanguage.TURKISH
            "uk" -> TranslateLanguage.UKRAINIAN
            "ur" -> TranslateLanguage.URDU
            "vi" -> TranslateLanguage.VIETNAMESE
            "zh" -> TranslateLanguage.CHINESE
            else -> {
                Log.w(TAG, "No ML Kit Translate mapping for: $bcp47Code")
                null
            }
        }
    }

    // ── Utility ───────────────────────────────────────────────────────

    /**
     * Language code → human readable name.
     * UI mein "Detected: Hindi" dikhane ke liye.
     */
    fun getLanguageDisplayName(langCode: String): String {
        return when (langCode.lowercase().take(2)) {
            "hi" -> "Hindi"
            "mr" -> "Marathi"
            "gu" -> "Gujarati"
            "bn" -> "Bengali"
            "ta" -> "Tamil"
            "te" -> "Telugu"
            "kn" -> "Kannada"
            "ur" -> "Urdu"
            "pa" -> "Punjabi"
            "en" -> "English"
            "fr" -> "French"
            "de" -> "German"
            "es" -> "Spanish"
            "zh" -> "Chinese"
            "ja" -> "Japanese"
            "ko" -> "Korean"
            "ar" -> "Arabic"
            "ru" -> "Russian"
            "pt" -> "Portuguese"
            "it" -> "Italian"
            "und" -> "Unknown"
            else -> langCode.uppercase()
        }
    }

    /**
     * Resources release karo.
     * ViewModel.onCleared() mein call karo.
     */
    fun close() {
        languageIdentifier.close()
        translatorCache.values.forEach { it.close() }
        translatorCache.clear()
        Log.d(TAG, "TranslationHelper closed — ${translatorCache.size} translators released")
    }
}

// ── Custom Exception ──────────────────────────────────────────────────

class TranslationException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)