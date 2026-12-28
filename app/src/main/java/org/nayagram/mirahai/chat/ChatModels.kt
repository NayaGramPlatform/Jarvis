package org.nayagram.mirahai.chat

import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Structured Markdown block for lightweight, dependency-free Compose rendering. */
sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletItem(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
}

object MarkdownBlockParser {
    fun parse(input: String): List<MarkdownBlock> {
        if (input.isBlank()) return emptyList()
        val lines = input.replace("\r\n", "\n").split("\n")
        val blocks = ArrayList<MarkdownBlock>()
        val paragraph = ArrayList<String>()
        var inCode = false
        var codeLang = ""
        val codeLines = ArrayList<String>()

        fun flushParagraph() {
            if (paragraph.isNotEmpty()) {
                blocks += MarkdownBlock.Paragraph(paragraph.joinToString("\n").trim())
                paragraph.clear()
            }
        }

        for (raw in lines) {
            val trimmed = raw.trim()
            if (trimmed.startsWith("```")) {
                if (!inCode) {
                    flushParagraph()
                    inCode = true
                    codeLang = trimmed.removePrefix("```").trim()
                    codeLines.clear()
                } else {
                    blocks += MarkdownBlock.CodeBlock(codeLang, codeLines.joinToString("\n"))
                    inCode = false
                    codeLang = ""
                    codeLines.clear()
                }
                continue
            }
            if (inCode) {
                codeLines += raw
                continue
            }
            if (trimmed.isEmpty()) {
                flushParagraph()
                continue
            }
            val headingMatch = Regex("^(#{1,3})\\s+(.*)$").matchEntire(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                blocks += MarkdownBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2].trim()
                )
                continue
            }
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
                flushParagraph()
                blocks += MarkdownBlock.BulletItem(trimmed.drop(2).trim())
                continue
            }
            paragraph += raw
        }

        if (inCode && codeLines.isNotEmpty()) {
            blocks += MarkdownBlock.CodeBlock(codeLang, codeLines.joinToString("\n"))
        }
        flushParagraph()
        return blocks
    }
}

object LanguageDetector {
    /**
     * Detects Bengali vs English automatically using Unicode script counts.
     * Returns BCP-47 locale tags suitable for Android TTS / SpeechRecognizer.
     */
    fun detectLocaleTag(text: String, preferredLanguage: String = "auto"): String {
        val pref = preferredLanguage.trim().lowercase()
        if (pref == "bn" || pref == "bn-bd" || pref == "bengali") return "bn-BD"
        if (pref == "en" || pref == "en-us" || pref == "english") return "en-US"

        var bengaliCount = 0
        var latinCount = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0980..0x09FF -> bengaliCount++
                in 0x0041..0x005A, in 0x0061..0x007A -> latinCount++
            }
        }
        return if (bengaliCount > 0 && bengaliCount >= latinCount / 3) "bn-BD" else "en-US"
    }
}

object ConversationTitleFormatter {
    const val MAX_TITLE_CHARS = 60

    fun sanitizeCustomTitle(raw: String): String =
        raw.replace(Regex("""\s+"""), " ")
            .filterNot { it.isISOControl() }
            .trim()
            .take(MAX_TITLE_CHARS)

    fun displayTitle(customTitle: String?, fallbackMessage: String): String {
        val cleanedCustom = customTitle?.let(::sanitizeCustomTitle).orEmpty()
        if (cleanedCustom.isNotEmpty()) return cleanedCustom
        val fallback = sanitizeCustomTitle(fallbackMessage)
        return fallback.ifBlank { "New chat" }
    }
}

enum class ChatErrorKind {
    CANCELLED,
    TIMEOUT,
    NETWORK,
    APP_CHECK,
    QUOTA,
    AUTH,
    MODEL_UNAVAILABLE,
    UNKNOWN
}

object ChatErrorFormatter {
    private val SECRET_REGEX = Regex("(AIza[0-9A-Za-z_\\-]{20,}|ghp_[0-9A-Za-z]{20,}|sk-[0-9A-Za-z_\\-]{20,})")

    fun classify(failure: Throwable): ChatErrorKind {
        if (failure is CancellationException) return ChatErrorKind.CANCELLED
        val msg = failure.message.orEmpty().lowercase()
        return when {
            failure is SocketTimeoutException || "timeout" in msg || "timed out" in msg || "deadline_exceeded" in msg ->
                ChatErrorKind.TIMEOUT
            failure is UnknownHostException || failure is IOException ||
                "network" in msg || "unable to resolve host" in msg || "connection reset" in msg ->
                ChatErrorKind.NETWORK
            "app check" in msg || "appcheck" in msg || "attestation" in msg || "play integrity" in msg ->
                ChatErrorKind.APP_CHECK
            "quota" in msg || "429" in msg || "resource_exhausted" in msg || "rate limit" in msg ->
                ChatErrorKind.QUOTA
            "permission" in msg || "403" in msg || "unauthenticated" in msg || "401" in msg ||
                "api_key_invalid" in msg || "invalid api key" in msg ->
                ChatErrorKind.AUTH
            "model not found" in msg || "404" in msg || "503" in msg || "unavailable" in msg || "overloaded" in msg ->
                ChatErrorKind.MODEL_UNAVAILABLE
            else -> ChatErrorKind.UNKNOWN
        }
    }

    fun format(failure: Throwable, languageTag: String = "en-US"): String {
        val isBn = languageTag.startsWith("bn")
        return when (classify(failure)) {
            ChatErrorKind.CANCELLED ->
                if (isBn) "অনুরোধটি বাতিল করা হয়েছে।" else "Request cancelled."
            ChatErrorKind.TIMEOUT ->
                if (isBn) "উত্তর পেতে সময় বেশি লাগছে। আবার চেষ্টা করুন।"
                else "Request timed out. Please try again."
            ChatErrorKind.NETWORK ->
                if (isBn) "ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না। সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                else "Network error. Check your internet connection and retry."
            ChatErrorKind.APP_CHECK ->
                if (isBn) "Firebase App Check যাচাই ব্যর্থ হয়েছে। কনফিগারেশন পরীক্ষা করুন।"
                else "Firebase App Check verification failed. Please check app configuration."
            ChatErrorKind.QUOTA ->
                if (isBn) "ব্যবহারের সীমা পূর্ণ হয়েছে। কিছুক্ষণ পর আবার চেষ্টা করুন।"
                else "Rate limit reached. Please wait a moment and try again."
            ChatErrorKind.AUTH ->
                if (isBn) "AI সেবায় প্রবেশের অনুমতি পাওয়া যায়নি। Firebase সেটিংস পরীক্ষা করুন।"
                else "Access denied by Firebase AI Logic. Check project permissions."
            ChatErrorKind.MODEL_UNAVAILABLE ->
                if (isBn) "AI মডেলটি এখন সাময়িকভাবে পাওয়া যাচ্ছে না। একটু পর আবার চেষ্টা করুন।"
                else "The AI model is temporarily unavailable. Please try again shortly."
            ChatErrorKind.UNKNOWN -> {
                val safeDetail = failure.message
                    ?.replace(SECRET_REGEX, "[redacted]")
                    ?.filterNot { it.isISOControl() }
                    ?.trim()
                    ?.take(140)
                if (!safeDetail.isNullOrBlank()) safeDetail
                else if (isBn) "অনুরোধটি সম্পন্ন করা যায়নি। আবার চেষ্টা করুন।"
                else "The request could not be completed. Please try again."
            }
        }
    }
}
