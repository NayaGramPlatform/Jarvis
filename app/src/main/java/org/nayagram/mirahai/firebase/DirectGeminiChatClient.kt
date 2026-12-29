package org.nayagram.mirahai.firebase

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Fallback REST client for Gemini text/attachment chat when Firebase AI Logic
 * is unavailable (e.g., App Check or Firebase permission failure) and the user
 * has configured their own Gemini API key in Settings.
 */
object DirectGeminiChatClient {
    private const val MODEL = "gemini-2.5-flash"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    data class Turn(val isUser: Boolean, val text: String)

    suspend fun generateReply(
        apiKey: String,
        systemPrompt: String,
        history: List<Turn>,
        prompt: String,
        attachmentBytes: ByteArray? = null,
        attachmentMimeType: String? = null
    ): String = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotEmpty()) { "Missing Gemini API key." }

        val contents = JSONArray()
        for (turn in history.takeLast(16)) {
            if (turn.text.isBlank()) continue
            contents.put(
                JSONObject()
                    .put("role", if (turn.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            )
        }

        val userParts = JSONArray()
        if (attachmentBytes != null && attachmentBytes.isNotEmpty() && !attachmentMimeType.isNullOrBlank()) {
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", attachmentMimeType)
                        .put("data", Base64.encodeToString(attachmentBytes, Base64.NO_WRAP))
                )
            )
        }
        userParts.put(JSONObject().put("text", prompt))
        contents.put(JSONObject().put("role", "user").put("parts", userParts))

        val payload = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent")
            .header("x-goog-api-key", cleanKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gemini API HTTP ${resp.code}")
            }
            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates") ?: return@withContext ""
            if (candidates.length() == 0) return@withContext ""
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts") ?: return@withContext ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                if (t.isNotEmpty()) sb.append(t)
            }
            sb.toString().trim()
        }
    }
}
