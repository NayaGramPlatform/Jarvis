package org.nayagram.mirahai.firebase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatContextTranscriptTest {

    @Test
    fun emptyOrUnsupportedHistoryProducesNoContext() {
        assertNull(ChatContextTranscript.build(emptyList()))
        assertNull(ChatContextTranscript.build(listOf("tool" to "ignored")))
    }

    @Test
    fun transcriptKeepsSpeakerLabelsAndChronologicalOrder() {
        val result = ChatContextTranscript.build(
            listOf("user" to "Hello", "assistant" to "Hi there")
        )

        assertEquals("User: Hello\n\nAssistant: Hi there", result)
    }

    @Test
    fun transcriptUsesOnlyTheMostRecentTurns() {
        val history = (1..30).map { "user" to "turn-$it" }
        val result = ChatContextTranscript.build(history).orEmpty()

        assertTrue(result.contains("turn-30"))
        assertTrue(result.contains("turn-7"))
        assertTrue(!result.contains("turn-6"))
    }

    @Test
    fun transcriptIsBoundedToMaximumCharacterCount() {
        val result = ChatContextTranscript.build(
            listOf("user" to "x".repeat(ChatContextTranscript.MAX_CHARS + 500))
        ).orEmpty()

        assertEquals(ChatContextTranscript.MAX_CHARS, result.length)
    }
}
