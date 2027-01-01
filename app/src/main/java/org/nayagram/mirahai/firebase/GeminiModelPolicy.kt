package org.nayagram.mirahai.firebase

import java.util.Locale

/**
 * Pure-JVM model selection, HTTP 404 fallback, error redaction, and user-facing
 * Bengali/English message policy for direct Gemini REST calls (Phase 20).
 */
object GeminiModelPolicy {

    /**
     * Ordered multimodal (text + image) Gemini models.
     * Avoids deprecated gemini-2.5-flash which returns HTTP 404 on v1beta.
     */
    val IMAGE_AND_TEXT_MODELS: List<String> = listOf(
        "gemini-3.8-flash",
        "gemini-3.5-flash-lite",
        "gemini-3.5-flash",
        "gemini-4-hydrogen"
    )

    val ALLOWED_IMAGE_MIMES: Set<String> = setOf(
        "image/jpeg",
        "image/png",
        "image/webp"
    )

    private val API_KEY_REGEX = Regex("""AIza[0-9A-Za-z_\-]{20,}""")
    private val BEARER_REGEX = Regex("""(?i)bearer\s+[A-Za-z0-9._\-]+""")
    private val MESSAGE_FIELD_REGEX = Regex("\"message\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

    fun normalizeImageMime(mimeType: String?): String? {
        val clean = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(";")?.trim().orEmpty()
        return when {
            clean == "image/jpg" -> "image/jpeg"
            clean in ALLOWED_IMAGE_MIMES -> clean
            else -> null
        }
    }

    /** Fallback to the next candidate model ONLY when the current model endpoint is missing (HTTP 404). */
    fun shouldFallbackOnHttpCode(httpCode: Int): Boolean = httpCode == 404

    /** Extracts a concise human-readable error message from a Gemini JSON error body, with secret redaction. */
    fun extractApiErrorMessage(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return ""
        val extracted = runCatching {
            MESSAGE_FIELD_REGEX.find(trimmed)
                ?.groupValues
                ?.getOrNull(1)
                ?.replace("\\\"", "\"")
                ?.replace("\\n", " ")
                ?.trim()
                .orEmpty()
        }.getOrDefault("")
        return redactSecrets(extracted.ifBlank { trimmed.take(180) }).take(220)
    }

    fun redactSecrets(text: String): String = text
        .replace(API_KEY_REGEX, "[REDACTED_KEY]")
        .replace(BEARER_REGEX, "Bearer [REDACTED]")
        .trim()

    fun formatFriendlyError(
        httpCode: Int?,
        apiMessage: String = "",
        preferBengali: Boolean = false
    ): String {
        val safeDetail = redactSecrets(apiMessage).take(140)
        return when (httpCode) {
            400 -> if (preferBengali) {
                "অনুরোধটি Gemini গ্রহণ করেনি (HTTP 400)। আবার চেষ্টা করুন বা অন্য ছবি তুলুন।"
            } else {
                "Gemini could not process this request (HTTP 400). Try capturing a clearer photo."
            }
            401, 403 -> if (preferBengali) {
                "Gemini API key সঠিক নয় অথবা অনুমতি নেই (HTTP $httpCode)। Settings থেকে কী যাচাই করুন।"
            } else {
                "Your Gemini API key was rejected or lacks permission (HTTP $httpCode). Check Settings."
            }
            404 -> if (preferBengali) {
                "Gemini মডেলটি পাওয়া যায়নি (HTTP 404)। অ্যাপ আপডেট করুন বা পরে আবার চেষ্টা করুন।"
            } else {
                "The requested Gemini model is unavailable (HTTP 404). Please try again later."
            }
            429 -> if (preferBengali) {
                "অনেক বেশি অনুরোধ পাঠানো হয়েছে (HTTP 429)। কিছুক্ষণ পর আবার চেষ্টা করুন।"
            } else {
                "Gemini rate limit reached (HTTP 429). Wait a moment and tap Retry."
            }
            in 500..599 -> if (preferBengali) {
                "Gemini সার্ভারে সাময়িক সমস্যা (HTTP $httpCode)। একটু পরে আবার চেষ্টা করুন।"
            } else {
                "Gemini service is temporarily busy (HTTP $httpCode). Please retry shortly."
            }
            else -> {
                val hint = if (safeDetail.isNotBlank()) " ($safeDetail)" else ""
                if (preferBengali) {
                    "ছবি বিশ্লেষণ করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।$hint"
                } else {
                    "Vision analysis failed. Check your connection and try again.$hint"
                }
            }
        }
    }
}
