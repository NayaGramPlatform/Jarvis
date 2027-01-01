package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.SharedCapabilityEngine
import org.nayagram.mirahai.browser.AiBrowserEngine
import org.nayagram.mirahai.browser.BrowserControlStatus
import org.nayagram.mirahai.browser.BrowserSecurityPolicy
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.firebase.GeminiModelPolicy
import org.nayagram.mirahai.handtracking.HandTrackingPolicy
import org.nayagram.mirahai.voice.VoiceSessionManager

class Phase20VisionAndHandTrackingTest {

    @Test
    fun geminiModelPolicyExcludesDeprecatedModelAndFallsBackOnlyOn404() {
        assertTrue(GeminiModelPolicy.IMAGE_AND_TEXT_MODELS.isNotEmpty())
        assertFalse(GeminiModelPolicy.IMAGE_AND_TEXT_MODELS.contains("gemini-2.5-flash"))
        assertEquals("image/jpeg", GeminiModelPolicy.normalizeImageMime("image/jpg"))
        assertEquals("image/png", GeminiModelPolicy.normalizeImageMime("IMAGE/PNG; charset=utf-8"))
        assertNull(GeminiModelPolicy.normalizeImageMime("text/plain"))

        assertTrue(GeminiModelPolicy.shouldFallbackOnHttpCode(404))
        assertFalse(GeminiModelPolicy.shouldFallbackOnHttpCode(400))
        assertFalse(GeminiModelPolicy.shouldFallbackOnHttpCode(401))
        assertFalse(GeminiModelPolicy.shouldFallbackOnHttpCode(403))
        assertFalse(GeminiModelPolicy.shouldFallbackOnHttpCode(429))
        assertFalse(GeminiModelPolicy.shouldFallbackOnHttpCode(500))
    }

    @Test
    fun geminiErrorExtractionRedactsSecretsAndFormatsFriendlyLocalizedMessages() {
        val raw = """{"error":{"code":403,"message":"API key AIzaSyFakeKey1234567890ABCDEFGHIJ invalid with Bearer secret_tok_999"}}"""
        val extracted = GeminiModelPolicy.extractApiErrorMessage(raw)
        assertFalse(extracted.contains("AIzaSyFakeKey"))
        assertFalse(extracted.contains("secret_tok_999"))
        assertTrue(extracted.contains("[REDACTED_KEY]"))
        assertTrue(extracted.contains("[REDACTED]"))

        val bn404 = GeminiModelPolicy.formatFriendlyError(404, "not found", preferBengali = true)
        val en404 = GeminiModelPolicy.formatFriendlyError(404, "not found", preferBengali = false)
        assertTrue(bn404.contains("404"))
        assertTrue(en404.contains("404"))
        assertNotEquals(bn404, en404)
        assertTrue(GeminiModelPolicy.formatFriendlyError(429, "", preferBengali = false).contains("429"))
        assertTrue(GeminiModelPolicy.formatFriendlyError(503, "", preferBengali = true).contains("503"))
    }

    @Test
    fun handCoordinateMappingHandlesRotationMirroringAndClamping() {
        val noMargin = HandTrackingPolicy.PointerCalibration(0f, 0f, 0f, 0f)
        val p0 = HandTrackingPolicy.mapLandmarkToScreen(0.2f, 0.3f, 0, isFrontCamera = false, calibration = noMargin)
        assertEquals(0.2f, p0.x, 0.001f)
        assertEquals(0.3f, p0.y, 0.001f)

        val frontMirror = HandTrackingPolicy.mapLandmarkToScreen(0.2f, 0.3f, 0, isFrontCamera = true, calibration = noMargin)
        assertEquals(0.8f, frontMirror.x, 0.001f)
        assertEquals(0.3f, frontMirror.y, 0.001f)

        val rot90 = HandTrackingPolicy.mapLandmarkToScreen(0.2f, 0.3f, 90, isFrontCamera = false, calibration = noMargin)
        assertEquals(0.7f, rot90.x, 0.001f)
        assertEquals(0.2f, rot90.y, 0.001f)

        val rot270 = HandTrackingPolicy.mapLandmarkToScreen(0.2f, 0.3f, 270, isFrontCamera = false, calibration = noMargin)
        assertEquals(0.3f, rot270.x, 0.001f)
        assertEquals(0.8f, rot270.y, 0.001f)

        val clamped = HandTrackingPolicy.mapLandmarkToScreen(1.8f, -0.5f, 0, isFrontCamera = false)
        assertEquals(1f, clamped.x, 0.001f)
        assertEquals(0f, clamped.y, 0.001f)
    }

    @Test
    fun pointerSmootherSuppressesMicroJitterAndFollowsIntentionalMotion() {
        val smoother = HandTrackingPolicy.PointerSmoother(HandTrackingPolicy.PointerSmoothingPreset.BALANCED)
        val first = smoother.smooth(HandTrackingPolicy.NormalizedPoint(0.50f, 0.50f))
        assertEquals(0.50f, first.x, 0.0001f)

        // Within dead-zone -> no jump
        val jitter = smoother.smooth(HandTrackingPolicy.NormalizedPoint(0.502f, 0.499f))
        assertEquals(0.50f, jitter.x, 0.0001f)
        assertEquals(0.50f, jitter.y, 0.0001f)

        // Large intentional move -> damped step toward target
        val moved = smoother.smooth(HandTrackingPolicy.NormalizedPoint(0.80f, 0.50f))
        assertTrue(moved.x > 0.50f && moved.x < 0.80f)
    }

    private fun buildHand(
        thumbTip: Pair<Float, Float>,
        indexUp: Boolean,
        middleUp: Boolean,
        ringUp: Boolean,
        pinkyUp: Boolean,
        indexTipOverride: Pair<Float, Float>? = null
    ): List<HandTrackingPolicy.HandLandmark> {
        val pts = MutableList(21) { HandTrackingPolicy.HandLandmark(0.5f, 0.8f) }
        pts[0] = HandTrackingPolicy.HandLandmark(0.5f, 0.9f) // WRIST
        pts[4] = HandTrackingPolicy.HandLandmark(thumbTip.first, thumbTip.second)
        pts[5] = HandTrackingPolicy.HandLandmark(0.45f, 0.7f) // INDEX_MCP (palm scale = ~0.206)
        pts[6] = HandTrackingPolicy.HandLandmark(0.45f, 0.6f)
        pts[8] = if (indexTipOverride != null) {
            HandTrackingPolicy.HandLandmark(indexTipOverride.first, indexTipOverride.second)
        } else {
            HandTrackingPolicy.HandLandmark(0.45f, if (indexUp) 0.40f else 0.78f)
        }
        pts[10] = HandTrackingPolicy.HandLandmark(0.50f, 0.6f)
        pts[12] = HandTrackingPolicy.HandLandmark(0.50f, if (middleUp) 0.38f else 0.78f)
        pts[14] = HandTrackingPolicy.HandLandmark(0.55f, 0.6f)
        pts[16] = HandTrackingPolicy.HandLandmark(0.55f, if (ringUp) 0.42f else 0.78f)
        pts[18] = HandTrackingPolicy.HandLandmark(0.60f, 0.62f)
        pts[20] = HandTrackingPolicy.HandLandmark(0.60f, if (pinkyUp) 0.45f else 0.78f)
        return pts
    }

    @Test
    fun gestureRecognizerAppliesConfidenceAndDwellAndManualPauseWins() {
        val recognizer = HandTrackingPolicy.GestureRecognizer()
        val pinched = buildHand(
            thumbTip = 0.44f to 0.41f,
            indexUp = true,
            middleUp = false,
            ringUp = false,
            pinkyUp = false,
            indexTipOverride = 0.45f to 0.40f
        )

        // Low confidence is always ignored
        val low = recognizer.classify(pinched, confidence = 0.30f)
        assertEquals(HandTrackingPolicy.HandGesture.NONE, low.gesture)
        assertFalse(low.clickTriggered)

        // First pinch frame does not trigger accidental click
        val p1 = recognizer.classify(pinched, confidence = 0.9f)
        assertFalse(p1.clickTriggered)

        // Second sustained frame triggers single click edge
        val p2 = recognizer.classify(pinched, confidence = 0.9f)
        assertTrue(p2.clickTriggered)
        assertEquals(HandTrackingPolicy.HandGesture.PINCH_CLICK, p2.gesture)

        // Holding transitions to drag without re-triggering click
        repeat(6) { recognizer.classify(pinched, confidence = 0.9f) }
        val drag = recognizer.classify(pinched, confidence = 0.9f)
        assertTrue(drag.isDragging)
        assertFalse(drag.clickTriggered)
        assertEquals(HandTrackingPolicy.HandGesture.HOLD_DRAG, drag.gesture)

        // State machine: gesture pause can be resumed by victory, but manual user pause ALWAYS wins
        val sm = HandTrackingPolicy.HandPointerStateMachine()
        sm.start()
        assertEquals(HandTrackingPolicy.TrackingStatus.PAUSED_BY_GESTURE, sm.onFrame(true, HandTrackingPolicy.HandGesture.PAUSE_PALM))
        assertEquals(HandTrackingPolicy.TrackingStatus.TRACKING, sm.onFrame(true, HandTrackingPolicy.HandGesture.RESUME_VICTORY))

        sm.pauseByUser()
        assertEquals(HandTrackingPolicy.TrackingStatus.PAUSED_BY_USER, sm.onFrame(true, HandTrackingPolicy.HandGesture.RESUME_VICTORY))
        assertEquals(HandTrackingPolicy.TrackingStatus.PAUSED_BY_USER, sm.onFrame(false, HandTrackingPolicy.HandGesture.NONE))
        sm.resumeByUser()
        assertEquals(HandTrackingPolicy.TrackingStatus.TRACKING, sm.onFrame(true, HandTrackingPolicy.HandGesture.MOVE))
    }

    @Test
    fun browserClearsStuckLoadingStatusInUserModeAndDetectsSignInUrls() {
        val engine = AiBrowserEngine()
        val tabId = engine.stateFlow.value.activeTabId
        engine.navigate(rawInput = "https://www.google.com/", fromAi = false)
        assertEquals("Loading…", engine.stateFlow.value.statusMessage)
        assertEquals(BrowserControlStatus.USER_CONTROLLED, engine.stateFlow.value.controlStatus)

        engine.onPageFinished(tabId, "https://www.google.com/", "Google", canBack = false, canForward = false)
        assertEquals("Loaded Google", engine.stateFlow.value.statusMessage)

        assertTrue(BrowserSecurityPolicy.isSignInOrCaptchaUrl("https://accounts.google.com/v3/signin/identifier"))
        assertTrue(BrowserSecurityPolicy.isSignInOrCaptchaUrl("https://www.google.com/sorry/index?continue=https://www.google.com"))
        assertTrue(BrowserSecurityPolicy.isSignInOrCaptchaUrl("https://example.com/auth?recaptcha=1"))
        assertFalse(BrowserSecurityPolicy.isSignInOrCaptchaUrl("https://www.bbc.com/bengali"))
        assertFalse(BrowserSecurityPolicy.isSignInOrCaptchaUrl("https://en.m.wikipedia.org/wiki/Bangladesh"))
    }

    @Test
    fun transcriptSanityFilterDropsForeignNoiseAndPreservesBengaliAndEnglish() {
        val mgr = VoiceSessionManager()
        mgr.onUserSpeechChunk("나한테 왜 그러시나")
        assertEquals("", mgr.stateFlow.value.userText)

        mgr.onUserSpeechChunk("Assalamu Alaikum Alhamdulillah. 나한테 왜 그러시나")
        assertEquals("Assalamu Alaikum Alhamdulillah.", mgr.stateFlow.value.userText)

        mgr.onUserSpeechChunk("আজকের খবর কী?")
        assertTrue(mgr.stateFlow.value.userText.contains("আজকের খবর কী?"))

        assertFalse(VoiceSessionManager.TranscriptSanityFilter.shouldAcceptChunk("こんにちは"))
        assertFalse(VoiceSessionManager.TranscriptSanityFilter.shouldAcceptChunk("你好世界"))
        assertFalse(VoiceSessionManager.TranscriptSanityFilter.shouldAcceptChunk("Привет мир"))
        assertTrue(VoiceSessionManager.TranscriptSanityFilter.shouldAcceptChunk("Ami bhalo achi 123"))
    }

    @Test
    fun sharedCapabilityParityIncludesHandTrackingAcrossAllPersonas() {
        val report = SharedCapabilityEngine.verifyParity()
        assertTrue(report.allEqual)
        assertEquals(AssistantPersona.entries.size, report.profiles.size)
        report.profiles.forEach { profile ->
            assertTrue(profile.supportsCameraVision)
            assertTrue(profile.supportsIntegratedBrowser)
            assertTrue(profile.supportsUnifiedAgentEngine)
            assertTrue(profile.supportsHandTracking)
        }
    }
}
