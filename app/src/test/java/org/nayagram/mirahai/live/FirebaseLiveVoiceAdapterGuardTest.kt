package org.nayagram.mirahai.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseLiveVoiceAdapterGuardTest {

    @Test
    fun defaultTransportFlagRemainsLegacyFallback() {
        assertFalse(LiveTransportConfig.DEFAULT_USE_FIREBASE_LIVE)
        assertEquals("gemini-4-live", LiveTransportConfig.FIREBASE_LIVE_MODEL)
        assertEquals("audio/pcm;rate=16000", LiveTransportConfig.INPUT_AUDIO_MIME_TYPE)
        assertEquals(24_000, LiveTransportConfig.OUTPUT_AUDIO_SAMPLE_RATE_HZ)
    }

    @Test
    fun generationGuardRejectsStaleAndClosedSessions() {
        val guard = LiveSessionGenerationGuard()
        assertFalse(guard.isCurrent(1L))
        assertEquals(-1L, guard.currentGeneration())

        val gen1 = guard.beginSession()
        assertTrue(guard.isCurrent(gen1))
        assertEquals(gen1, guard.currentGeneration())

        val gen2 = guard.beginSession()
        assertTrue(gen2 > gen1)
        assertFalse("Old session generation must be rejected", guard.isCurrent(gen1))
        assertTrue(guard.isCurrent(gen2))

        guard.closeSession()
        assertFalse(guard.isCurrent(gen2))
        assertEquals(-1L, guard.currentGeneration())
    }

    @Test
    fun transportSelectionAndApiKeyRulesAreSafe() {
        assertEquals(LiveVoiceTransport.LEGACY_WEBSOCKET, LiveTransportConfig.resolveTransport(false))
        assertEquals(LiveVoiceTransport.FIREBASE_AI_LOGIC, LiveTransportConfig.resolveTransport(true))

        assertTrue(LiveTransportConfig.requiresApiKey(LiveVoiceTransport.LEGACY_WEBSOCKET))
        assertFalse(LiveTransportConfig.requiresApiKey(LiveVoiceTransport.FIREBASE_AI_LOGIC))

        assertFalse(LiveTransportConfig.isVoiceReady(useFirebaseLive = false, apiKey = null))
        assertFalse(LiveTransportConfig.isVoiceReady(useFirebaseLive = false, apiKey = "   "))
        assertTrue(LiveTransportConfig.isVoiceReady(useFirebaseLive = false, apiKey = "test-key"))
        assertTrue(LiveTransportConfig.isVoiceReady(useFirebaseLive = true, apiKey = null))

        assertEquals("bn-BD", LiveTransportConfig.speechLanguageCode("bn"))
        assertEquals("en-US", LiveTransportConfig.speechLanguageCode("en"))
        assertEquals(null, LiveTransportConfig.speechLanguageCode("auto"))
    }
}
