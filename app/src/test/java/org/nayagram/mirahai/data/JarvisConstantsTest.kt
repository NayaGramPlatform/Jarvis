package org.nayagram.mirahai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JarvisConstantsTest {

    @Test
    fun resolvesEveryBuiltInVoiceUsingCanonicalSpelling() {
        JarvisConstants.ALL_VOICES.forEach { voice ->
            assertEquals(voice, JarvisConstants.resolveVoiceName(voice))
        }
    }

    @Test
    fun resolvesVoiceNamesWithoutCaseSensitivityOrOuterWhitespace() {
        assertEquals("Aoede", JarvisConstants.resolveVoiceName("  aOeDe  "))
        assertEquals("Kore", JarvisConstants.resolveVoiceName("kore"))
        assertEquals("Zephyr", JarvisConstants.resolveVoiceName("ZEPHYR"))
    }

    @Test
    fun rejectsUnknownAndBlankVoiceNames() {
        assertNull(JarvisConstants.resolveVoiceName("Unknown"))
        assertNull(JarvisConstants.resolveVoiceName(""))
        assertNull(JarvisConstants.resolveVoiceName("   "))
    }

    @Test
    fun builtInVoiceListContainsEightUniqueNames() {
        assertEquals(8, JarvisConstants.ALL_VOICES.size)
        assertEquals(8, JarvisConstants.ALL_VOICES.distinct().size)
    }
    @Test
    fun wakePhrasesUseMirahBrandAndDoNotAcceptLegacyJarvisPhrase() {
        assertEquals(listOf("hey mirah", "ok mirah", "mirah"), JarvisConstants.WAKE_PHRASES)
    }
}
