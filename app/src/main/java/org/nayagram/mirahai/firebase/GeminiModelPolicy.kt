package org.nayagram.mirahai.firebase

import java.util.Locale

/**
 * Pure-JVM model selection, HTTP fallback policy, error redaction, and user-facing
 * Bengali/English message policy for direct Gemini REST calls (Phases 20 & 22).
 */
object GeminiModelPolicy {

    /**
     * Ordered multimodal (text + image) Gemini models verified against current API catalog.
     * Excludes deprecated gemini-2.5-flash and non-existent gemini-3.8-flash / gemini-3.5-flash
     * aliases that caused HTTP 404 errors in Camera Vision and Chat.
     */
    val IMAGE_AND_TEXT_MODELS: List<String> = listOf(
        "gemini-helium",
        "gemini-3.5-flash-lite",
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

    /** Fallback strictly on missing model endpoint (HTTP 404). */
    fun shouldFallbackOnHttpCode(httpCode: Int): Boolean = httpCode == 404

    /**
     * Extended fallback check used by DirectGeminiChatClient: tries the next verified
     * model candidate on 404 (not found), 502/503/504 (temporarily unavailable/overloaded),
     * or 400 explicitly reporting an unsupported/missing model. Never retries auth errors (401/403).
     */
    fun shouldFallbackOnError(httpCode: Int, apiMessage: String): Boolean {
        if (httpCode == 404 || httpCode == 502 || httpCode == 503 || httpCode == 504) return true
        if (httpCode == 400) {
            val lower = apiMessage.lowercase(Locale.US)
            if (("model" in lower) &&
                ("not found" in lower || "not supported" in lower || "does not exist" in lower || "invalid" in lower)
            ) {
                return true
            }
        }
        return false
    }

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

    /** Redacted diagnostic metadata safe to display in UI or Activity Log (zero secrets/payloads). */
    fun formatDiagnosticSummary(
        httpCode: Int?,
        triedModels: List<String>,
        apiMessage: String = ""
    ): String = buildString {
        if (httpCode != null) append("HTTP $httpCode") else append("Network/Client error")
        if (triedModels.isNotEmpty()) {
            append(" · models: ")
            append(triedModels.joinToString(" → "))
        }
        val cleanMsg = redactSecrets(apiMessage).take(90)
        if (cleanMsg.isNotBlank()) {
            append(" · ")
            append(cleanMsg)
        }
    }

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
                "Gemini API key সঠিক নয় অথবা অনুমতি নেই (HTTP $httpCode)। Settings থেকে কী যাচাই করুন।"
            } else {
                "Your Gemini API key was rejected or lacks permission (HTTP $httpCode). Check Settings."
            }
            404 -> if (preferBengali) {
                "Gemini মডেলটি পাওয়া যায়নি (HTTP 404)। API key ও মডেল অ্যাক্সেস যাচাই করে আবার চেষ্টা করুন।"
            } else {
                "The requested Gemini model was not found (HTTP 404). Verify model access and retry."
            }
            429 -> if (preferBengali) {
                "অনেক বেশি অনুরোধ পাঠানো হয়েছে (HTTP 429)। কিছুক্ষণ পর আবার চেষ্টা করুন।"
            } else {
                "Gemini rate limit reached (HTTP 429). Wait a moment and tap Retry."
            }
            in 500..599 -> if (preferBengali) {
                "Gemini সার্ভারে সাময়িক সমস্যা (HTTP $httpCode)। একটু পরে আবার চেষ্টা করুন।"
            } else {
                "Gemini service is temporarily busy (HTTP $httpCode). Please retry shortly."
            }
            else -> {
                val hint = if (safeDetail.isNotBlank()) " ($safeDetail)" else ""
                if (preferBengali) {
                    "ছবি বিশ্লেষণ করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।$hint"
                } else {
                    "Vision analysis failed. Check your connection and try again.$hint"
                }
            }
        }
    }
}
