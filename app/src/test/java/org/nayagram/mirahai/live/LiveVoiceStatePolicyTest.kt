package org.nayagram.mirahai.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.ui.orb.OrbState

class LiveVoiceStatePolicyTest {

    @Test
    fun mapsAllSixLiveVoiceStatesToExpectedOrbStates() {
        assertEquals(OrbState.STANDBY, LiveVoiceState.DISCONNECTED.toOrbState())
        assertEquals(OrbState.STANDBY, LiveVoiceState.ERROR.toOrbState())
        assertEquals(OrbState.THINKING, LiveVoiceState.CONNECTING.toOrbState())
        assertEquals(OrbState.THINKING, LiveVoiceState.THINKING.toOrbState())
        assertEquals(OrbState.LISTENING, LiveVoiceState.LISTENING.toOrbState())
        assertEquals(OrbState.SPEAKING, LiveVoiceState.SPEAKING.toOrbState())
    }

    @Test
    fun sessionActiveFlagMatchesConnectionLifecycle() {
        assertFalse(LiveVoiceState.DISCONNECTED.isSessionActive())
        assertFalse(LiveVoiceState.ERROR.isSessionActive())
        assertTrue(LiveVoiceState.CONNECTING.isSessionActive())
        assertTrue(LiveVoiceState.LISTENING.isSessionActive())
        assertTrue(LiveVoiceState.THINKING.isSessionActive())
        assertTrue(LiveVoiceState.SPEAKING.isSessionActive())
    }

    @Test
    fun lifecycleTransitionsCoverConnectingListeningThinkingSpeakingAndError() {
        val connecting = LiveVoiceSessionPolicy.onSessionStartRequested(
            current = LiveVoiceState.DISCONNECTED,
            canStart = true
        )
        assertEquals(LiveVoiceState.CONNECTING, connecting)

        assertEquals(
            LiveVoiceState.LISTENING,
            LiveVoiceSessionPolicy.onSessionStartRequested(LiveVoiceState.LISTENING, canStart = true)
        )

        val listening = LiveVoiceSessionPolicy.onSetupComplete(connecting)
        assertEquals(LiveVoiceState.LISTENING, listening)

        val speaking = LiveVoiceSessionPolicy.onPlaybackChanged(
            current = listening,
            isPlaying = true,
            toolRunning = false
        )
        assertEquals(LiveVoiceState.SPEAKING, speaking)

        val interrupted = LiveVoiceSessionPolicy.onUserInterrupt(
            current = speaking,
            setupCompleted = true,
            toolRunning = false
        )
        assertEquals(LiveVoiceState.LISTENING, interrupted)

        val thinking = LiveVoiceSessionPolicy.onToolExecutionChanged(
            current = interrupted,
            toolRunning = true,
            isPlaying = false
        )
        assertEquals(LiveVoiceState.THINKING, thinking)

        assertEquals(
            LiveVoiceState.LISTENING,
            LiveVoiceSessionPolicy.onToolExecutionChanged(thinking, toolRunning = false, isPlaying = false)
        )

        assertEquals(LiveVoiceState.ERROR, LiveVoiceSessionPolicy.onFailure())
        assertEquals(LiveVoiceState.ERROR, LiveVoiceSessionPolicy.onStopped(hadError = true))
        assertEquals(LiveVoiceState.DISCONNECTED, LiveVoiceSessionPolicy.onStopped(hadError = false))
    }

    @Test
    fun userInterruptRespectsPendingSetupAndRunningTool() {
        assertEquals(
            LiveVoiceState.CONNECTING,
            LiveVoiceSessionPolicy.onUserInterrupt(LiveVoiceState.CONNECTING, setupCompleted = false, toolRunning = false)
        )
        assertEquals(
            LiveVoiceState.THINKING,
            LiveVoiceSessionPolicy.onUserInterrupt(LiveVoiceState.SPEAKING, setupCompleted = true, toolRunning = true)
        )
        assertEquals(
            LiveVoiceState.DISCONNECTED,
            LiveVoiceSessionPolicy.onUserInterrupt(LiveVoiceState.DISCONNECTED, setupCompleted = false, toolRunning = false)
        )
    }

    @Test
    fun cannotStartWithoutConfigEntersErrorState() {
        assertEquals(
            LiveVoiceState.ERROR,
            LiveVoiceSessionPolicy.onSessionStartRequested(LiveVoiceState.DISCONNECTED, canStart = false)
        )
    }

    @Test
    fun errorClassifierAndSanitizerRedactSecretsAndMapCommonErrors() {
        assertEquals("invalid api key", LiveVoiceSessionPolicy.classifyConnectionError(401, "unauthorized"))
        assertEquals("invalid api key", LiveVoiceSessionPolicy.classifyConnectionError(403, "forbidden"))
        assertEquals("quota limit reached", LiveVoiceSessionPolicy.classifyConnectionError(429, "resource_exhausted"))
        assertEquals("model unavailable", LiveVoiceSessionPolicy.classifyConnectionError(404, "not found"))
        assertEquals("server error (503)", LiveVoiceSessionPolicy.classifyConnectionError(503, "unavailable"))
        assertEquals("connection timed out", LiveVoiceSessionPolicy.classifyConnectionError(null, "Socket timeout"))

        val redacted = LiveVoiceSessionPolicy.sanitizeErrorSummary("Bad key AIzaSy12345678901234567890")
        assertFalse(redacted.contains("AIza", ignoreCase = true))
        assertTrue(redacted.contains("[redacted]"))
        assertEquals("connection failed", LiveVoiceSessionPolicy.sanitizeErrorSummary("   "))
    }
}
