package org.nayagram.mirahai.chat

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ChatConversationLogicTest {
    @Test
    fun detectsBengaliAndEnglishAutomatically() {
        assertEquals("bn-BD", LanguageDetector.detectLocaleTag("আসসালামু আলাইকুম, কেমন আছেন?", "auto"))
        assertEquals("en-US", LanguageDetector.detectLocaleTag("Hello, how are you today?", "auto"))
        assertEquals("bn-BD", LanguageDetector.detectLocaleTag("Hello", "bn"))
        assertEquals("en-US", LanguageDetector.detectLocaleTag("বাংলা", "en"))
    }

    @Test
    fun parsesHeadingsBulletsParagraphsAndCodeBlocks() {
        val sample = """
            # Mirah AI
            বাংলা ও English একসাথে কাজ করে।
            - প্রথম পয়েন্ট
            - Second item
            ```kotlin
            fun greet() = println("Salam")
            ```
        """.trimIndent()
        val blocks = MarkdownBlockParser.parse(sample)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals("Mirah AI", (blocks[0] as MarkdownBlock.Heading).text)
        assertTrue(blocks[1] is MarkdownBlock.Paragraph)
        assertTrue(blocks[2] is MarkdownBlock.BulletItem)
        assertTrue(blocks[3] is MarkdownBlock.BulletItem)
        assertTrue(blocks[4] is MarkdownBlock.CodeBlock)
        assertEquals("kotlin", (blocks[4] as MarkdownBlock.CodeBlock).language)
        assertTrue((blocks[4] as MarkdownBlock.CodeBlock).code.contains("Salam"))
    }

    @Test
    fun formatsAndSanitizesConversationTitles() {
        assertEquals("My chat", ConversationTitleFormatter.displayTitle("  My\nchat  ", "ignored"))
        assertEquals("বাংলা প্রশ্ন", ConversationTitleFormatter.displayTitle(null, "  বাংলা\tপ্রশ্ন  "))
        assertEquals("New chat", ConversationTitleFormatter.displayTitle("", "   "))
        assertEquals(
            ConversationTitleFormatter.MAX_TITLE_CHARS,
            ConversationTitleFormatter.displayTitle(null, "a".repeat(200)).length
        )
    }

    @Test
    fun formatsCancellationAndNetworkErrorsInBothLanguages() {
        val bnCancel = ChatErrorFormatter.format(CancellationException("stop"), "bn-BD")
        val enCancel = ChatErrorFormatter.format(CancellationException("stop"), "en-US")
        assertTrue(bnCancel.contains("বাতিল"))
        assertTrue(enCancel.contains("cancelled", ignoreCase = true))

        val bnNet = ChatErrorFormatter.format(UnknownHostException("host"), "bn-BD")
        val enNet = ChatErrorFormatter.format(UnknownHostException("host"), "en-US")
        assertTrue(bnNet.contains("ইন্টারনেট"))
        assertTrue(enNet.contains("Network", ignoreCase = true))

        val appCheck = ChatErrorFormatter.format(RuntimeException("AppCheck attestation failed"), "en-US")
        assertTrue(appCheck.contains("App Check"))

        val redacted = ChatErrorFormatter.format(RuntimeException("Key AIza123456789012345678901234567890"), "en-US")
        assertTrue(!redacted.contains("AIza"))
    }

    @Test
    fun classifiesTimeoutQuotaAuthAndUnavailableErrors() {
        assertEquals(ChatErrorKind.TIMEOUT, ChatErrorFormatter.classify(SocketTimeoutException("read timed out")))
        assertEquals(ChatErrorKind.QUOTA, ChatErrorFormatter.classify(RuntimeException("HTTP 429 RESOURCE_EXHAUSTED")))
        assertEquals(ChatErrorKind.AUTH, ChatErrorFormatter.classify(RuntimeException("401 API_KEY_INVALID")))
        assertEquals(ChatErrorKind.MODEL_UNAVAILABLE, ChatErrorFormatter.classify(RuntimeException("503 overloaded")))

        val bnTimeout = ChatErrorFormatter.format(SocketTimeoutException("timed out"), "bn-BD")
        val enQuota = ChatErrorFormatter.format(RuntimeException("429 quota"), "en-US")
        assertTrue(bnTimeout.contains("সময়"))
        assertTrue(enQuota.contains("Rate limit", ignoreCase = true))
    }
}
