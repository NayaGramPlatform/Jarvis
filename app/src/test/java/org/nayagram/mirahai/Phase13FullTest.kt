package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.SharedCapabilityEngine
import org.nayagram.mirahai.cursor.CursorControlEngine
import org.nayagram.mirahai.data.AssistantIdentity
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.live.PromptBuilder
import org.nayagram.mirahai.vision.CameraVisionPolicy
import org.nayagram.mirahai.voice.VoiceSessionManager

class Phase13FullTest {

    @Test
    fun voiceManagerEnforcesSingleOutputEngineAndDuplicateSuppression() {
        var now = 1_000L
        val mgr = VoiceSessionManager(duplicateWindowMs = 1_500L, clockMs = { now })

        val g1 = mgr.beginOutput(
            engine = VoiceSessionManager.OutputEngine.GEMINI_LIVE,
            persona = AssistantPersona.MIRAH,
            textPreview = "Hello Boss!"
        )
        assertNotNull(g1)
        assertTrue(mgr.isOutputOwner(VoiceSessionManager.OutputEngine.GEMINI_LIVE, g1!!))

        // Duplicate identical output inside window is suppressed
        now = 1_400L
        val dup = mgr.beginOutput(
            engine = VoiceSessionManager.OutputEngine.ANDROID_TTS,
            persona = AssistantPersona.MIRAH,
            textPreview = "hello boss!"
        )
        assertNull(dup)
        assertTrue(mgr.isOutputOwner(VoiceSessionManager.OutputEngine.GEMINI_LIVE, g1))

        // New output from ANDROID_TTS supersedes GEMINI_LIVE immediately
        now = 1_600L
        val g2 = mgr.beginOutput(
            engine = VoiceSessionManager.OutputEngine.ANDROID_TTS,
            persona = AssistantPersona.MIRAH,
            textPreview = "Opening YouTube now."
        )
        assertNotNull(g2)
        assertFalse(mgr.isOutputOwner(VoiceSessionManager.OutputEngine.GEMINI_LIVE, g1))
        assertTrue(mgr.isOutputOwner(VoiceSessionManager.OutputEngine.ANDROID_TTS, g2!!))

        // User interruption invalidates active generation
        val g3 = mgr.interrupt()
        assertTrue(g3 > g2)
        assertFalse(mgr.isOutputOwner(VoiceSessionManager.OutputEngine.ANDROID_TTS, g2))
        assertEquals(VoiceSessionManager.VoiceDiagnosticState.INTERRUPTED, mgr.stateFlow.value.diagnosticState)
    }

    @Test
    fun voiceManagerTracksLiveSubtitlesAndMandatoryFailureReason() {
        val mgr = VoiceSessionManager()
        mgr.onUserSpeechChunk("Play the")
        mgr.onUserSpeechChunk("current video")
        assertEquals(VoiceSessionManager.ActiveSpeaker.USER, mgr.stateFlow.value.activeSpeaker)
        assertEquals("Play the current video", mgr.stateFlow.value.userText)

        mgr.onAssistantSpeechChunk("Sure, playing")
        mgr.onAssistantSpeechChunk("it now.")
        assertEquals(VoiceSessionManager.ActiveSpeaker.ASSISTANT, mgr.stateFlow.value.activeSpeaker)
        assertEquals("Sure, playing it now.", mgr.stateFlow.value.assistantText)

        // Failed state always produces a non-blank user-readable reason
        mgr.setDiagnosticState(VoiceSessionManager.VoiceDiagnosticState.FAILED, "")
        assertTrue(mgr.stateFlow.value.errorReason.isNotBlank())

        // Reset to idle keeps selected delivery mode
        mgr.setDeliveryMode(VoiceSessionManager.DeliveryMode.STORYTELLING)
        mgr.clearToIdle()
        assertEquals(VoiceSessionManager.VoiceDiagnosticState.IDLE, mgr.stateFlow.value.diagnosticState)
        assertEquals(VoiceSessionManager.DeliveryMode.STORYTELLING, mgr.stateFlow.value.deliveryMode)
    }

    @Test
    fun voiceDeliveryModesAndPersonaProfilesConsistent() {
        AssistantPersona.entries.forEach { persona ->
            val profile = VoiceSessionManager.profileFor(persona)
            assertTrue(profile.displayName.isNotBlank())
            assertTrue(profile.assignedVoice.isNotBlank())
            assertTrue(profile.deliveryTone.isNotBlank())

            VoiceSessionManager.DeliveryMode.entries.forEach { mode ->
                val block = VoiceSessionManager.buildDeliveryPromptBlock(persona, mode)
                assertTrue(block.contains(mode.displayLabel))
                assertTrue(block.contains(profile.displayName))
                assertTrue(block.contains("copyrighted lyrics"))

                val prompt = PromptBuilder.build(
                    userName = "Boss",
                    language = "bn",
                    persona = persona,
                    deliveryMode = mode
                )
                assertTrue(prompt.contains("VOICE DELIVERY & PERSONA CONSISTENCY"))
            }
        }
    }

    @Test
    fun cursorControlEngineValidatesConfidenceRotationAppSwitchDialogAndTakeover() {
        val engine = CursorControlEngine(minTargetConfidence = 0.65f)
        engine.updateObservation(app = "com.google.android.youtube", signature = "sig-1", rotation = 0)

        // Valid high-confidence action on matching state
        assertTrue(
            engine.validateAiAction(
                targetConfidence = 0.85f,
                currentApp = "com.google.android.youtube",
                currentSignature = "sig-1",
                currentRotation = 0
            ) is CursorControlEngine.ValidationResult.Valid
        )

        // Low confidence rejected
        assertTrue(
            engine.validateAiAction(0.40f, "com.google.android.youtube", "sig-1", 0)
                is CursorControlEngine.ValidationResult.Rejected
        )

        // Foreground app change rejected
        assertTrue(
            engine.validateAiAction(0.90f, "org.telegram.messenger", "sig-1", 0)
                is CursorControlEngine.ValidationResult.Rejected
        )

        // Rotation rejected
        assertTrue(
            engine.validateAiAction(0.90f, "com.google.android.youtube", "sig-1", 90)
                is CursorControlEngine.ValidationResult.Rejected
        )

        // Unexpected dialog rejected
        assertTrue(
            engine.validateAiAction(0.90f, "com.google.android.youtube", "sig-1", 0, dialogAppearedUnexpectedly = true)
                is CursorControlEngine.ValidationResult.Rejected
        )

        // Stale screen signature rejected
        assertTrue(
            engine.validateAiAction(0.90f, "com.google.android.youtube", "sig-2", 0)
                is CursorControlEngine.ValidationResult.Rejected
        )

        // Human takeover immediately pauses AI
        engine.onUserTakeover(0.3f, 0.4f)
        assertEquals(CursorControlEngine.ControlOwner.USER, engine.stateFlow.value.owner)
        assertTrue(
            engine.validateAiAction(0.95f, "com.google.android.youtube", "sig-1", 0)
                is CursorControlEngine.ValidationResult.Rejected
        )

        // Resume AI returns control cleanly
        engine.resumeAi()
        assertEquals(CursorControlEngine.ControlOwner.AI, engine.stateFlow.value.owner)
        assertTrue(
            engine.validateAiAction(0.90f, "com.google.android.youtube", "sig-1", 0)
                is CursorControlEngine.ValidationResult.Valid
        )

        // Stop cancels all automation
        engine.stopAll()
        assertEquals(CursorControlEngine.ControlOwner.STOPPED, engine.stateFlow.value.owner)
        assertTrue(
            engine.validateAiAction(0.99f, "com.google.android.youtube", "sig-1", 0)
                is CursorControlEngine.ValidationResult.Rejected
        )
    }

    @Test
    fun cameraVisionPolicySeparatesObservedInferredUncertainAndSupportsBnEn() {
        val bnPrompts = CameraVisionPolicy.QUICK_PROMPTS.filter { it.isBengali }
        val enPrompts = CameraVisionPolicy.QUICK_PROMPTS.filter { !it.isBengali }
        assertTrue(bnPrompts.size >= 3)
        assertTrue(enPrompts.size >= 3)
        assertTrue(CameraVisionPolicy.PRIVACY_NOTICE.contains("Capture & Ask"))

        AssistantPersona.entries.forEach { persona ->
            val sys = CameraVisionPolicy.buildSystemPrompt(persona)
            assertTrue(sys.contains("Observed"))
            assertTrue(sys.contains("Inferred"))
            assertTrue(sys.contains("Uncertain"))
            assertTrue(sys.contains(persona.displayName))
        }

        assertTrue(CameraVisionPolicy.normalizeUserQuery("", preferBengali = true).contains("ছবিতে"))
        assertTrue(CameraVisionPolicy.normalizeUserQuery("", preferBengali = false).contains("Describe"))
        assertTrue(CameraVisionPolicy.sanitizeVisionResponse("   ").contains("lighting"))
    }

    @Test
    fun allThreePersonasShareEqualPhase13CapabilitiesAndVersionIs1110() {
        val report = SharedCapabilityEngine.verifyParity()
        assertTrue("Parity mismatch: ${report.differences}", report.allEqual)
        assertEquals(3, report.profiles.size)
        report.profiles.forEach { p ->
            assertTrue(p.supportsCameraVision)
            assertTrue(p.supportsScreenIntelligence)
            assertTrue(p.supportsUnifiedVoiceManager)
            assertTrue(p.supportsActionCursor)
        }
        assertEquals("1.12.0", AssistantIdentity.DEFAULT.versionName)
    }
}
