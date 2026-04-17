package com.example.smartsummaryapp
// app/src/main/java/com/yourname/smartsummary/ocr/OcrHelper.kt

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OcrHelper @Inject constructor() {

    companion object {
        private const val TAG = "OcrHelper"

        // Ek line mein itne se kam characters hain
        // toh wo line skip ho jayegi (noise filter)
        private const val MIN_LINE_LENGTH = 2

        // Confidence threshold — ML Kit 0.0 to 1.0 deta hai
        // 0.5 se kam confidence wale elements skip karo
        private const val MIN_CONFIDENCE = 0.5f
    }

    // ── Recognizer Instance ───────────────────────────────────────────

    /**
     * TextRecognizer — ML Kit ka main OCR engine.
     *
     * TextRecognizerOptions.DEFAULT_OPTIONS = Latin script (English, French, etc.)
     *
     * Agar Hindi bhi chahiye toh:
     * import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
     * val recognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
     *
     * Dono ek saath use nahi kar sakte — alag alag recognizer instances banao.
     */
    private val latinRecognizer: TextRecognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    // ── Main Public Function ──────────────────────────────────────────

    /**
     * Bitmap leke full text extract karo.
     *
     * suspend function hai — coroutine context mein call karo.
     * ViewModel mein: viewModelScope.launch { ocrHelper.extractText(bitmap) }
     *
     * @param bitmap  CameraX se aaya hua photo
     * @return        Extracted text as String, blank if nothing found
     */
    suspend fun extractText(bitmap: Bitmap): String {
        return try {
            // Step 1: Bitmap → InputImage
            // InputImage ML Kit ka wrapper hai — direct Bitmap nahi dete
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            // 0 = rotation degrees — CameraManager mein pehle hi rotate kar diya

            // Step 2: OCR run karo
            // .await() = coroutines-play-services ka extension
            // ML Kit ka Task<Text> ko suspend function mein convert karta hai
            val result = latinRecognizer.process(inputImage).await()

            Log.d(TAG, "OCR complete — blocks found: ${result.textBlocks.size}")

            // Step 3: Result parse karo
            parseOcrResult(result)

        } catch (e: Exception) {
            Log.e(TAG, "OCR failed", e)
            throw OcrException("Text extract nahi hua: ${e.message}", e)
        }
    }

    /**
     * Dono scripts ek saath scan karo — English + Hindi mixed document.
     * Dono results merge karke return karo.
     *
     * Note: Yeh experimental hai — accuracy thodi kam hoti hai mixed scripts mein.
     */
    suspend fun extractTextMultiScript(bitmap: Bitmap): String {
        val inputImage = InputImage.fromBitmap(bitmap, 0)

        // Latin recognizer
        val latinResult = runCatching {
            latinRecognizer.process(inputImage).await()
        }.getOrNull()

        val latinText = latinResult?.let { parseOcrResult(it) } ?: ""

        // Devanagari recognizer — sirf tab banao jab chahiye
        // (alag import aur dependency chahiye — Step 1.2 mein add kiya tha)
        //
        // val devanagariRecognizer = TextRecognition.getClient(
        //     DevanagariTextRecognizerOptions.Builder().build()
        // )
        // val devanagariResult = devanagariRecognizer.process(inputImage).await()
        // val devanagariText = parseOcrResult(devanagariResult)

        return latinText  // Abhi sirf Latin return karo
    }

    // ── Result Parser ─────────────────────────────────────────────────

    /**
     * ML Kit ka Text object parse karo aur clean string banao.
     *
     * ML Kit 3-level hierarchy deta hai:
     *
     * Text
     * └── TextBlock    (paragraph jaisa — ek region of text)
     *     └── Line     (ek line of text)
     *         └── Element  (ek word)
     *             └── Symbol   (ek character — rarely needed)
     *
     * Hum Line level pe kaam karenge — word level se cleaner output milta hai
     */
    private fun parseOcrResult(ocrResult: com.google.mlkit.vision.text.Text): String {

        // Edge case — koi text nahi mila
        if (ocrResult.textBlocks.isEmpty()) {
            Log.d(TAG, "No text blocks found in image")
            return ""
        }

        val resultBuilder = StringBuilder()

        ocrResult.textBlocks.forEach { block ->
            // ── TextBlock Level ──────────────────────────────────────
            // Ek block = physically alag region (jaise heading alag, body alag)
            // Block ke baad blank line add karo — paragraphs separate rahein

            val blockText = processBlock(block)

            if (blockText.isNotBlank()) {
                resultBuilder.append(blockText)
                resultBuilder.append("\n\n")  // paragraph gap
            }
        }

        val finalText = resultBuilder.toString().trim()
        Log.d(TAG, "Extracted text length: ${finalText.length} chars")

        return finalText
    }

    /**
     * Ek TextBlock process karo.
     * Block mein saari Lines collect karo.
     */
    private fun processBlock(
        block: com.google.mlkit.vision.text.Text.TextBlock
    ): String {

        val blockBuilder = StringBuilder()

        block.lines.forEach { line ->
            val lineText = processLine(line)

            if (lineText.isNotBlank()) {
                blockBuilder.append(lineText)
                blockBuilder.append("\n")
            }
        }

        return blockBuilder.toString().trimEnd()
    }

    /**
     * Ek Line process karo.
     *
     * Line.text direct use kar sakte hain — ML Kit already join karta hai.
     * Lekin hum elements bhi check karte hain confidence ke liye.
     */
    private fun processLine(
        line: com.google.mlkit.vision.text.Text.Line
    ): String {

        // Very short lines skip karo — OCR artifacts hote hain
        if (line.text.trim().length < MIN_LINE_LENGTH) {
            return ""
        }

        // Sirf punctuation wali lines skip karo
        if (line.text.trim().matches(Regex("[^a-zA-Z0-9\\u0900-\\u097F]+"))) {
            return ""
        }

        // Confidence check — low confidence lines skip karo
        // line.confidence = average of all elements in line
        val lineConfidence = line.elements
            .mapNotNull { it.confidence }
            .average()
            .takeIf { !it.isNaN() }
            ?.toFloat() ?: 1.0f   // confidence nahi mila toh include karo

        if (lineConfidence < MIN_CONFIDENCE) {
            Log.d(TAG, "Skipping low confidence line: '${line.text}' ($lineConfidence)")
            return ""
        }

        return line.text.trim()
    }

    // ── Cleanup ───────────────────────────────────────────────────────

    /**
     * Recognizer resources release karo.
     * ViewModel onCleared() mein call karo.
     */
    fun close() {
        latinRecognizer.close()
        Log.d(TAG, "OcrHelper closed")
    }
}

// ── Custom Exception ──────────────────────────────────────────────────

class OcrException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)