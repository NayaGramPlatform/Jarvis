package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.SharedCapabilityEngine
import org.nayagram.mirahai.agent.UnifiedAgentEngine
import org.nayagram.mirahai.audio.RoboticSoundCue
import org.nayagram.mirahai.audio.RoboticSoundSynthesizer
import org.nayagram.mirahai.cursor.AirMousePolicy
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.firebase.GeminiModelPolicy

class Phase21AirMouseAndReliabilityTest {

    @Test
    fun airMousePolicyFailsClosedAndEnforcesCooldown() {
        // Unauthorized / opted-out / paused states MUST block gesture dispatch
        assertFalse(
            AirMousePolicy.isGestureDispatchAllowed(
                accessibilityEnabled = false,
                systemGesturesEnabled = true,
                isUserPaused = false,
                lastTapMs = 0L,
                nowMs = 1_000L
            )
        )
        assertFalse(
            AirMousePolicy.isGestureDispatchAllowed(
                accessibilityEnabled = true,
                systemGesturesEnabled = false,
                isUserPaused = false,
                lastTapMs = 0L,
                nowMs = 1_000L
            )
        )
        assertFalse(
            AirMousePolicy.isGestureDispatchAllowed(
                accessibilityEnabled = true,
                systemGesturesEnabled = true,
                isUserPaused = true,
                lastTapMs = 0L,
                nowMs = 1_000L
            )
        )
        // Cooldown prevents accidental rapid double-tap
        assertFalse(
            AirMousePolicy.isGestureDispatchAllowed(
                accessibilityEnabled = true,
                systemGesturesEnabled = true,
                isUserPaused = false,
                lastTapMs = 1_000L,
                nowMs = 1_150L
            )
        )
        // Valid tap after cooldown succeeds
        assertTrue(
            AirMousePolicy.isGestureDispatchAllowed(
                accessibilityEnabled = true,
                systemGesturesEnabled = true,
                isUserPaused = false,
                lastTapMs = 1_000L,
                nowMs = 1_300L
            )
        )
        assertTrue(
            AirMousePolicy.isDragDispatchAllowed(
                accessibilityEnabled = true,
                systemGesturesEnabled = true,
                isUserPaused = false
            )
        )
        assertFalse(
            AirMousePolicy.isDragDispatchAllowed(
                accessibilityEnabled = true,
                systemGesturesEnabled = false,
                isUserPaused = false
            )
        )
    }

    @Test
    fun airMouseThemesAndSizesFallBackSafely() {
        assertEquals(AirMousePolicy.SparkleTheme.STARLIGHT_CYAN, AirMousePolicy.SparkleTheme.fromId("unknown"))
        assertEquals(AirMousePolicy.SparkleTheme.SOLAR_GOLD, AirMousePolicy.SparkleTheme.fromId("solar_gold"))
        assertEquals(AirMousePolicy.CursorSize.STANDARD, AirMousePolicy.CursorSize.fromId(null))
        assertEquals(AirMousePolicy.CursorSize.LARGE, AirMousePolicy.CursorSize.fromId("LARGE"))
        assertEquals("Mirah AirMouse", AirMousePolicy.BRAND_NAME)
        assertEquals(0.02f, AirMousePolicy.clampNormalized(-1f), 0.0001f)
        assertEquals(0.98f, AirMousePolicy.clampNormalized(2f), 0.0001f)
    }

    @Test
    fun airMouseSparkleClickSoundSynthesizesValidBoundedPcmAndRespectsMute() {
        assertEquals(0, RoboticSoundSynthesizer.synthesize(RoboticSoundCue.AIR_MOUSE_CLICK, volume = 0f).size)

        val pcm = RoboticSoundSynthesizer.synthesize(RoboticSoundCue.AIR_MOUSE_CLICK, volume = 0.65f)
        assertTrue("Expected non-empty 16-bit PCM waveform", pcm.size > 1_000)
        assertEquals("16-bit PCM must be even byte count", 0, pcm.size % 2)

        var peakAbs = 0
        for (i in 0 until pcm.size step 2) {
            val low = pcm[i].toInt() and 0xFF
            val high = pcm[i + 1].toInt()
            val sample = (high shl 8) or low
            val mag = if (sample < 0) -sample else sample
            if (mag > peakAbs) peakAbs = mag
        }
        assertTrue("Expected audible sparkle waveform", peakAbs > 100)
        assertTrue("Peak must stay safely below clipping", peakAbs < 32_767)
    }

    @Test
    fun unifiedAgentSupportsHandTrackingModalityAndManualPause() {
        val engine = UnifiedAgentEngine()
        engine.beginTask(
            request = "Track hand pointer",
            modality = UnifiedAgentEngine.Modality.HAND_TRACKING,
            persona = AssistantPersona.MIRAH,
            allowDuplicate = true
        )
        assertEquals(UnifiedAgentEngine.Modality.HAND_TRACKING, engine.stateFlow.value.activeModality)
        engine.onUserTakeover("Paused by user")
        val gate = engine.validateExecution(UnifiedAgentEngine.Modality.HAND_TRACKING)
        assertTrue(gate is UnifiedAgentEngine.ActionGateDecision.Blocked)
    }

    @Test
    fun geminiModelPolicyContainsVerifiedCurrentModelsAndExcludesDeprecated() {
        assertTrue(GeminiModelPolicy.IMAGE_AND_TEXT_MODELS.contains("gemini-helium"))
        assertTrue(GeminiModelPolicy.IMAGE_AND_TEXT_MODELS.contains("gemini-3.5-flash-lite"))
        assertTrue(GeminiModelPolicy.IMAGE_AND_TEXT_MODELS.contains("gemini-4-hydrogen"))
        assertFalse(GeminiModelPolicy.IMAGE_AND_TEXT_MODELS.contains("gemini-3.8-flash"))
        assertFalse(GeminiModelPolicy.IMAGE_AND_TEXT_MODELS.contains("gemini-3.5-flash"))
        assertFalse(GeminiModelPolicy.IMAGE_AND_TEXT_MODELS.contains("gemini-2.5-flash"))
    }

    @Test
    fun sharedCapabilityParityIncludesAirMouseAcrossAllPersonas() {
        val report = SharedCapabilityEngine.verifyParity()
        assertTrue(report.allEqual)
        assertEquals(AssistantPersona.entries.size, report.profiles.size)
        report.profiles.forEach { profile ->
            assertTrue(profile.supportsHandTracking)
            assertTrue(profile.supportsAirMouse)
            assertTrue(profile.supportsCameraVision)
            assertTrue(profile.supportsIntegratedBrowser)
            assertTrue(profile.supportsUnifiedAgentEngine)
        }
    }
}
