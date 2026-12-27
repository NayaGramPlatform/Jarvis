package org.nayagram.mirahai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryPolicyTest {
    @Test
    fun normalizesLanguageCodesAndNames() {
        assertEquals("auto", MemoryPolicy.normalizeLanguage(null))
        assertEquals("bn", MemoryPolicy.normalizeLanguage("BN"))
        assertEquals("en", MemoryPolicy.normalizeLanguage(" en "))
        assertEquals("auto", MemoryPolicy.normalizeLanguage("fr"))
        assertEquals("বাংলা", MemoryPolicy.languageDisplayLabel("bn"))
        assertEquals("Mirah User", MemoryPolicy.sanitizeUserName("  Mirah\nUser  "))
    }

    @Test
    fun requiresOptInMemoryEnabled() {
        val result = MemoryPolicy.validateMemoryNote(
            memoryEnabled = false,
            existingCount = 0,
            rawText = "I prefer short Bengali answers"
        )
        assertEquals(MemoryPolicy.SaveResult.MemoryDisabled, result)
    }

    @Test
    fun blocksSensitiveDataWithoutExplicitConsent() {
        assertTrue(MemoryPolicy.containsLikelySensitiveData("my password is secret"))
        assertTrue(MemoryPolicy.containsLikelySensitiveData("আমার ওটিপি 123456"))
        assertTrue(MemoryPolicy.containsLikelySensitiveData("AIzaSyA12345678901234567890123456789"))
        assertFalse(MemoryPolicy.containsLikelySensitiveData("I prefer Bengali summaries"))

        val blocked = MemoryPolicy.validateMemoryNote(
            memoryEnabled = true,
            existingCount = 0,
            rawText = "password: example",
            explicitSensitiveConsent = false
        )
        assertEquals(MemoryPolicy.SaveResult.SensitiveBlocked, blocked)

        val consented = MemoryPolicy.validateMemoryNote(
            memoryEnabled = true,
            existingCount = 0,
            rawText = "password: example",
            explicitSensitiveConsent = true
        )
        assertTrue(consented is MemoryPolicy.SaveResult.Allowed)
    }

    @Test
    fun enforcesMaxNoteLimit() {
        val res = MemoryPolicy.validateMemoryNote(
            memoryEnabled = true,
            existingCount = MemoryPolicy.MAX_MEMORY_NOTES,
            rawText = "One more preference"
        )
        assertEquals(MemoryPolicy.SaveResult.LimitReached, res)
    }
}
