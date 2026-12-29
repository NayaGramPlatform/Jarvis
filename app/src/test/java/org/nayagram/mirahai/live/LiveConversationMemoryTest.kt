package org.nayagram.mirahai.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveConversationMemoryTest {

    @Test
    fun retainsBoundedRollingTurnsSanitizesSecretsAndDedupesRepeats() {
        val memory = LiveConversationMemory(maxTurns = 3, maxChars = 400)
        memory.appendUserTurn("আমার নাম রহিম")
        memory.appendUserTurn("আমার নাম রহিম") // duplicate ignored
        memory.appendAssistantTurn("ভালো আছো রহিম?")
        memory.appendUserTurn("password=supersecret গল্প বলো")
        memory.appendAssistantTurn("এক দেশে ছিল এক রাজা")

        assertEquals(3, memory.size())
        val ctx = memory.buildPromptContext()
        assertFalse(ctx.contains("supersecret"))
        assertTrue(ctx.contains("[redacted]"))
        assertTrue(ctx.contains("এক দেশে ছিল এক রাজা"))
        assertFalse(ctx.contains("আমার নাম রহিম"))

        memory.clear()
        assertEquals(0, memory.size())
        assertEquals("", memory.buildPromptContext())
    }
}
