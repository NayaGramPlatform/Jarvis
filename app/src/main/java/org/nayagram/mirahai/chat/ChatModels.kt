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
        raw.filterNot { it.isISOControl() }
            .trim()
            .replace(Regex("\\s+"), " ")
            .take(MAX_TITLE_CHARS)

    fun displayTitle(customTitle: String?, fallbackMessage: String): String {
        val cleanedCustom = customTitle?.let(::sanitizeCustomTitle).orEmpty()
        if (cleanedCustom.isNotEmpty()) return cleanedCustom
        val fallback = fallbackMessage
            .filterNot { it.isISOControl() }
            .trim()
            .replace(Regex("\\s+"), " ")
            .take(MAX_TITLE_CHARS)
        return fallback.ifBlank { "New chat" }
    }
}

object ChatErrorFormatter {
    fun format(failure: Throwable, languageTag: String = "en-US"): String {
        if (failure is CancellationException) {
            return if (languageTag.startsWith("bn")) "অনুরোধটি বাতিল করা হয়েছে।" else "Request cancelled."
        }
        val msg = failure.message.orEmpty().lowercase()
        val isBn = languageTag.startsWith("bn")
        return when {
            failure is UnknownHostException || failure is SocketTimeoutException || failure is IOException ||
                "network" in msg || "timeout" in msg || "unable to resolve host" in msg ->
                if (isBn) "ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না। সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                else "Network error. Check your internet connection and retry."
            "app check" in msg || "appcheck" in msg || "attestation" in msg || "play integrity" in msg ->
                if (isBn) "Firebase App Check যাচাই ব্যর্থ হয়েছে। কনফিগারেশন পরীক্ষা করুন।"
                else "Firebase App Check verification failed. Please check app configuration."
            "quota" in msg || "429" in msg || "resource_exhausted" in msg || "rate limit" in msg ->
                if (isBn) "ব্যবহারের সীমা পূর্ণ হয়েছে। কিছুক্ষণ পর আবার চেষ্টা করুন।"
                else "Rate limit reached. Please wait a moment and try again."
            "permission" in msg || "403" in msg || "unauthenticated" in msg || "401" in msg ->
                if (isBn) "AI সেবায় প্রবেশের অনুমতি পাওয়া যায়নি। Firebase সেটিংস পরীক্ষা করুন।"
                else "Access denied by Firebase AI Logic. Check project permissions."
            else -> {
                val safeDetail = failure.message
                    ?.replace(Regex("AIza[0-9A-Za-z_\\-]{20,}"), "[redacted]")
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
