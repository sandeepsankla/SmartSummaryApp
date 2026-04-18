package com.example.smartsummaryapp.repo

// app/src/main/java/com/yourname/smartsummary/repository/SummaryRepository.kt

import android.content.Context
import android.util.Log
import com.example.smartsummaryapp.entity.SummaryDao
import com.example.smartsummaryapp.entity.SummaryEntity
import com.example.smartsummaryapp.model.SummarySource
import com.google.gson.Gson
import com.google.mlkit.nl.languageid.LanguageIdentification
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import com.google.gson.reflect.TypeToken


@Singleton
class SummaryRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        private const val TAG = "SummaryRepository"

        // Anthropic API — fallback ke liye
        private const val ANTHROPIC_API_URL =
            "https://api.anthropic.com/v1/messages"
        private const val ANTHROPIC_API_KEY =
            "***REMOVED***"   // ← BuildConfig mein rakhna better hai
        private const val MODEL = "claude-sonnet-4-20250514"

        // Kitne words se chhota text summarize karne layak hai
        private const val MIN_WORDS_FOR_SUMMARY = 20
    }

    // ── On-Device Check ───────────────────────────────────────────────

    /**
     * Check karo ki device Gemini Nano support karta hai ya nahi.
     * Pixel 8+ = true, baaki = false
     */
    suspend fun isOnDeviceSummarizationAvailable(): Boolean =
        withContext(Dispatchers.IO) {
            try {
                // AICore service available hai ya nahi check karo
                val aiCoreAvailable = context.packageManager
                    .hasSystemFeature("android.hardware.type.aicore")

                Log.d(TAG, "AICore available: $aiCoreAvailable")
                aiCoreAvailable
            } catch (e: Exception) {
                Log.w(TAG, "AICore check failed: ${e.message}")
                false
            }
        }

    // ── Main Summarize Function ───────────────────────────────────────

    /**
     * Text ko summarize karo.
     * Flow emit karta hai — streaming ke liye.
     *
     * @param text          Summarize karna hai yeh text
     * @param useOnDevice   true = Gemini Nano try karo, false = direct API
     */
    fun summarize(
        text: String,
        useOnDevice: Boolean = false
    ): Flow<SummaryChunk> = flow {

        // Validation
        val wordCount = text.trim().split("\\s+".toRegex()).size
        if (wordCount < MIN_WORDS_FOR_SUMMARY) {
            emit(SummaryChunk.Error(
                "Text bahut chhota hai summarize karne ke liye. " +
                        "Kam se kam $MIN_WORDS_FOR_SUMMARY words chahiye."
            ))
            return@flow
        }

        if (useOnDevice) {
            // On-device try karo — fail hone pe API fallback
            try {
                emitAll(summarizeOnDevice(text))
            } catch (e: Exception) {
                Log.w(TAG, "On-device failed, falling back to API: ${e.message}")
                emitAll(summarizeViaApi(text))
            }
        } else {
            emitAll(summarizeViaApi(text))
        }

    }.flowOn(Dispatchers.IO)

    // ── On-Device Summarization (Gemini Nano) ─────────────────────────

    private fun summarizeOnDevice(text: String): Flow<SummaryChunk> = flow {
        // AICore / Gemini Nano integration
        // Note: Yeh experimental API hai — actual class names
        // Google ke release ke saath change ho sakti hain

        try {
            // Placeholder — actual AICore SDK integration
            // Real implementation mein yeh hoga:
            //
            // val session = GenerativeModel(
            //     modelName = "gemini-nano"
            // ).startChat()
            //
            // session.sendMessageStream("Summarize: $text").collect { chunk ->
            //     emit(SummaryChunk.Token(chunk.text ?: ""))
            // }

            // Abhi ke liye — API fallback use karo
            // Jab AICore SDK stable ho, upar wala uncomment karna
            Log.d(TAG, "On-device summarization not fully implemented yet, using API")
            emitAll(summarizeViaApi(text, source = SummarySource.ON_DEVICE))

        } catch (e: Exception) {
            throw e   // Upar wala catch karega, API fallback hoga
        }
    }

    // ── API Summarization (Anthropic — Fallback) ──────────────────────

    private fun summarizeViaApi(
        text: String,
        source: SummarySource = SummarySource.API_FALLBACK
    ): Flow<SummaryChunk> = flow {

      /*  // ── MOCK RESPONSE — testing ke liye ──────────────
        // Credits aane ke baad yeh block remove karna
        emit(SummaryChunk.Complete("""
        • AI is transforming work and daily life significantly.
        • ML models now perform tasks needing human intelligence.
        • Key capabilities include image recognition and translation.
        • Companies are adopting AI for efficiency and new products.
    """.trimIndent()))
        return@flow
        // ── MOCK END ───*/




        emit(SummaryChunk.Started(source))

        try {
            val prompt = buildSummarizationPrompt(text)

            val connection = (URL(ANTHROPIC_API_URL).openConnection()
                    as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-api-key", ANTHROPIC_API_KEY)
                setRequestProperty("anthropic-version", "2023-06-01")
                doOutput = true
                connectTimeout = 30_000
                readTimeout = 60_000
            }

            // Request body
            val requestBody = JSONObject().apply {
                put("model", MODEL)
                put("max_tokens", 1024)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    })
                })
            }.toString()

            // Send request
            connection.outputStream.use { os ->
                os.write(requestBody.toByteArray(Charsets.UTF_8))
            }

            // Response read karo
            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                val errorBody = connection.errorStream
                    ?.bufferedReader()
                    ?.readText() ?: "Unknown error"
                emit(SummaryChunk.Error("API error $responseCode: $errorBody"))
                return@flow
            }

            val responseBody = connection.inputStream
                .bufferedReader()
                .readText()

            // Parse response
            val summary = parseAnthropicResponse(responseBody)
            emit(SummaryChunk.Complete(summary))

            connection.disconnect()

        } catch (e: Exception) {
            Log.e(TAG, "API call failed", e)
            emit(SummaryChunk.Error("Summary nahi bana: ${e.message}"))
        }
    }

    // ── Helper Functions ──────────────────────────────────────────────

    private fun buildSummarizationPrompt(text: String): String = """
        Please summarize the following text concisely in 3-5 bullet points.
        Focus on the key information and main ideas.
        Keep the summary in the same language as the input text.
        
        Text to summarize:
        $text
        
        Summary:
    """.trimIndent()

    private fun parseAnthropicResponse(responseBody: String): String {
        return try {
            val json = JSONObject(responseBody)
            val contentArray = json.getJSONArray("content")
            val firstContent = contentArray.getJSONObject(0)
            firstContent.getString("text")
        } catch (e: Exception) {
            Log.e(TAG, "Response parse failed: $responseBody", e)
            "Summary parse karne mein error aaya."
        }
    }

    suspend fun saveSummary(text: String, apiKey: String, dao: SummaryDao) {
        val embedding = getEmbedding(text, apiKey)
        val entity = SummaryEntity(
            text = text,
            embedding = Gson().toJson(embedding),
            category = detectCategory(text),  // auto detect ✅
            language = detectLanguage(text)   // ML Kit se (neeche hai)
        )
        dao.insert(entity)
    }
    private fun detectCategory(text: String): String {
        val lower = text.lowercase()
        return when {
            listOf("cab","taxi","ride","airport",
                "transport","bus","train","metro")
                .any { keyword -> lower.contains(keyword) } -> "transport"
            listOf("food","restaurant","eat",
                "recipe","biryani","dinner","lunch")
                .any { keyword -> lower.contains(keyword) } -> "food"
            listOf("weather","rain","temperature",
                "forecast","sunny","cloudy")
                .any { keyword -> lower.contains(keyword) } -> "weather"
            else -> "general"
        }
    }

    private suspend fun detectLanguage(text: String): String {
        return suspendCoroutine { continuation ->
            LanguageIdentification.getClient()
                .identifyLanguage(text)
                .addOnSuccessListener { lang ->
                    continuation.resume(
                        if (lang == "und") "en" else lang
                    )
                }
                .addOnFailureListener {
                    continuation.resume("en")
                }
        }
    }

    suspend fun findSimilar(
        queryText: String,
        apiKey: String,
        dao: SummaryDao
    ): List<Pair<SummaryEntity, Float>> {
        val queryEmbedding = getEmbedding(queryText, apiKey)
        val category = detectCategory(queryText)

        // Index use karega — sirf relevant category mein search ⚡
        val filtered = dao.getByCategory(category)
            .ifEmpty { dao.getAll() } // fallback agar category match na ho

        return filtered
            .map { entity ->
                val type = object : TypeToken<List<Float>>() {}.type
                val embedding: List<Float> = Gson().fromJson(entity.embedding, type)
                Pair(entity, cosineSimilarity(queryEmbedding, embedding))
            }
            .sortedByDescending { it.second }
            .take(3)
    }


    suspend fun getEmbedding(text: String, apiKey: String): List<Float> {
        return withContext(Dispatchers.IO) {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-embedding-001:embedContent?key=$apiKey")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
                connectTimeout = 30000
                readTimeout = 30000
            }

            val body = """
            {
              "model": "models/gemini-embedding-001",
              "content": {
                "parts": [{"text": "$text"}]
              },
              "taskType": "SEMANTIC_SIMILARITY"
            }
        """.trimIndent()

            connection.outputStream.use { it.write(body.toByteArray()) }

            val responseCode = connection.responseCode
            if (responseCode != 200) {
                val error = connection.errorStream?.bufferedReader()?.readText()
                throw Exception("API Error $responseCode: $error")
            }

            val response = connection.inputStream.bufferedReader().readText()
            val values = JSONObject(response)
                .getJSONObject("embedding")
                .getJSONArray("values")
            List(values.length()) { i -> values.getDouble(i).toFloat() }
        }
    }
    private fun cosineSimilarity(a: List<Float>, b: List<Float>): Float {
        val dot = a.zip(b).sumOf { (x, y) -> (x * y).toDouble() }
        val magA = Math.sqrt(a.sumOf { (it * it).toDouble() })
        val magB = Math.sqrt(b.sumOf { (it * it).toDouble() })
        return (dot / (magA * magB)).toFloat()
    }

}

// ── Sealed class for Flow emissions ──────────────────────────────────

sealed class SummaryChunk {
    data class Started(val source: SummarySource) : SummaryChunk()
    data class Token(val text: String) : SummaryChunk()       // streaming ke liye
    data class Complete(val text: String) : SummaryChunk()
    data class Error(val message: String) : SummaryChunk()
}



