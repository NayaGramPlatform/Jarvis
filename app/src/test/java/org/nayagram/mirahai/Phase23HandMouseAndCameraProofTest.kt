package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.SharedCapabilityEngine
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.firebase.GeminiModelPolicy
import org.nayagram.mirahai.handtracking.HandTrackingPolicy
import org.nayagram.mirahai.vision.CameraVisionPolicy

class Phase23HandMouseAndCameraProofTest {

    @Test
    fun handTrackingDiagnosticsSeparateLayersAndRejectFakeMovement() {
        val initial = HandTrackingPolicy.HandTrackingDiagnostics()
        assertFalse(initial.hasRealMovement())
        assertTrue(initial.formatSummaryLine().contains("A:rx=0/an=0"))
        assertTrue(initial.formatSummaryLine().contains("C:ptr=none"))

        // No movement when previous point is null or movement is below sensor noise threshold
        assertFalse(
            HandTrackingPolicy.shouldCountPointerMove(
                previous = null,
                current = HandTrackingPolicy.NormalizedPoint(0.5f, 0.5f)
            )
        )
        assertFalse(
            HandTrackingPolicy.shouldCountPointerMove(
                previous = HandTrackingPolicy.NormalizedPoint(0.500f, 0.500f),
                current = HandTrackingPolicy.NormalizedPoint(0.501f, 0.501f)
            )
        )
        // NaN / Infinity never counted as movement
        assertFalse(
            HandTrackingPolicy.shouldCountPointerMove(
                previous = HandTrackingPolicy.NormalizedPoint(0.5f, 0.5f),
                current = HandTrackingPolicy.NormalizedPoint(Float.NaN, 0.5f)
            )
        )
        // Real movement beyond epsilon is counted
        assertTrue(
            HandTrackingPolicy.shouldCountPointerMove(
                previous = HandTrackingPolicy.NormalizedPoint(0.40f, 0.50f),
                current = HandTrackingPolicy.NormalizedPoint(0.42f, 0.50f)
            )
        )

        val live = initial.copy(
            framesReceived = 24L,
            framesAnalyzed = 12L,
            imageWidth = 640,
            imageHeight = 480,
            lastRotationDegrees = 270,
            modelInitialized = true,
            handsDetectedCount = 8L,
            lastHandCountInFrame = 1,
            lastConfidence = 0.87f,
            lastInferenceMs = 28L,
            lastMappedX = 0.34f,
            lastMappedY = 0.62f,
            pointerMovedCount = 5L,
            lastGesture = HandTrackingPolicy.HandGesture.PINCH_CLICK,
            dispatchAcceptedCount = 2L,
            dispatchCompletedCount = 1L,
            dispatchCancelledCount = 1L
        )
        assertTrue(live.hasRealMovement())
        val line = live.formatSummaryLine()
        assertTrue(line.contains("A:rx=24/an=12 640x480 r270°"))
        assertTrue(line.contains("B:hd=8/1 c=87% 28ms"))
        assertTrue(line.contains("C:ptr=(0.34,0.62) Δ5"))
        assertTrue(line.contains("D:PINCH_CLICK"))
        assertTrue(line.contains("E/F:2/1/1"))
    }

    @Test
    fun transientFrameErrorsDoNotPermanentlyLockTracking() {
        assertFalse(HandTrackingPolicy.shouldMarkUnavailable(isFatalInit = false, consecutiveFrameErrors = 1))
        assertFalse(HandTrackingPolicy.shouldMarkUnavailable(isFatalInit = false, consecutiveFrameErrors = 4))
        assertTrue(
            HandTrackingPolicy.shouldMarkUnavailable(
                isFatalInit = false,
                consecutiveFrameErrors = HandTrackingPolicy.MAX_CONSECUTIVE_FRAME_ERRORS
            )
        )
        assertTrue(HandTrackingPolicy.shouldMarkUnavailable(isFatalInit = true, consecutiveFrameErrors = 0))
    }

    @Test
    fun handTrackingPhase23StatusLabelsAreTruthful() {
        assertEquals("HAND DETECTED", HandTrackingPolicy.formatPhase23Status(HandTrackingPolicy.TrackingStatus.TRACKING, false))
        assertEquals("NO HAND", HandTrackingPolicy.formatPhase23Status(HandTrackingPolicy.TrackingStatus.NO_HAND, false))
        assertEquals("TRACKING PAUSED", HandTrackingPolicy.formatPhase23Status(HandTrackingPolicy.TrackingStatus.PAUSED_BY_USER, false))
        assertEquals("TRACKING PAUSED", HandTrackingPolicy.formatPhase23Status(HandTrackingPolicy.TrackingStatus.PAUSED_BY_GESTURE, false))
        assertEquals("TRACKING ERROR", HandTrackingPolicy.formatPhase23Status(HandTrackingPolicy.TrackingStatus.UNAVAILABLE, false))

        assertTrue(HandTrackingPolicy.formatPhase23Status(HandTrackingPolicy.TrackingStatus.TRACKING, true).contains("HAND DETECTED"))
        assertTrue(HandTrackingPolicy.formatPhase23Status(HandTrackingPolicy.TrackingStatus.NO_HAND, true).contains("NO HAND"))
    }

    @Test
    fun cameraVisionPhase23StatesAndMetaSummaryMatchContract() {
        assertEquals("CAMERA READY", CameraVisionPolicy.VisionStatus.PREVIEW_READY.englishLabel)
        assertEquals("CAPTURING IMAGE", CameraVisionPolicy.VisionStatus.CAPTURING.englishLabel)
        assertEquals("IMAGE CAPTURED", CameraVisionPolicy.VisionStatus.IMAGE_CAPTURED.englishLabel)
        assertEquals("SENDING TO GEMINI", CameraVisionPolicy.VisionStatus.SENDING.englishLabel)
        assertEquals("ANALYZING IMAGE", CameraVisionPolicy.VisionStatus.ANALYZING.englishLabel)
        assertEquals("ANALYSIS COMPLETE", CameraVisionPolicy.VisionStatus.ANALYSIS_COMPLETED.englishLabel)
        assertEquals("ANALYSIS FAILED", CameraVisionPolicy.VisionStatus.ANALYSIS_FAILED.englishLabel)
        assertEquals("NETWORK UNAVAILABLE", CameraVisionPolicy.VisionStatus.NETWORK_UNAVAILABLE.englishLabel)
        assertEquals("CAMERA PERMISSION REQUIRED", CameraVisionPolicy.VisionStatus.PERMISSION_NEEDED.englishLabel)

        val meta = CameraVisionPolicy.VisionRequestMeta(
            captureSeqId = 7L,
            timestampMs = 1700000000000L,
            lensLabel = "Rear",
            mimeType = "image/jpeg",
            widthPx = 1024,
            heightPx = 768,
            imageBytes = 86_016,
            modelUsed = "gemini-helium",
            httpCode = 200,
            latencyMs = 1340L
        )
        val summary = meta.formatCompactSummary()
        assertTrue(summary.contains("#7"))
        assertTrue(summary.contains("1024×768"))
        assertTrue(summary.contains("84KB image/jpeg"))
        assertTrue(summary.contains("gemini-helium"))
        assertTrue(summary.contains("HTTP 200"))
        assertTrue(summary.contains("1340ms"))
    }

    @Test
    fun cameraAppNameDetectionCatchesSystemCameraRedirectCases() {
        assertTrue(CameraVisionPolicy.isCameraAppName("Camera"))
        assertTrue(CameraVisionPolicy.isCameraAppName("camera"))
        assertTrue(CameraVisionPolicy.isCameraAppName("Open Camera"))
        assertTrue(CameraVisionPolicy.isCameraAppName("ক্যামেরা"))
        assertFalse(CameraVisionPolicy.isCameraAppName("YouTube"))
        assertFalse(CameraVisionPolicy.isCameraAppName("WhatsApp"))
        assertFalse(CameraVisionPolicy.isCameraAppName(""))
    }

    @Test
    fun geminiPolicyNeverIncludesDeprecatedOrInvalidModelsAndRedactsSecrets() {
        val models = GeminiModelPolicy.IMAGE_AND_TEXT_MODELS
        assertFalse(models.contains("gemini-2.5-flash"))
        assertFalse(models.contains("gemini-3.5-flash"))
        assertFalse(models.contains("gemini-3.8-flash"))
        assertTrue(models.contains("gemini-helium"))

        val fakeKey = "AIzaSy" + "TESTKEY_" + "12345678901234567890"
        val redacted = GeminiModelPolicy.formatDiagnosticSummary(
            httpCode = 403,
            triedModels = listOf("gemini-helium"),
            apiMessage = "Bad key $fakeKey and Bearer my.secret.token"
        )
        assertFalse(redacted.contains("AIzaSyTESTKEY"))
        assertFalse(redacted.contains("my.secret.token"))
        assertTrue(redacted.contains("[REDACTED_KEY]"))
        assertTrue(redacted.contains("Bearer [REDACTED]"))
    }

    @Test
    fun allPersonasRetainEqualCameraAndHandTrackingCapabilities() {
        val parity = SharedCapabilityEngine.verifyParity()
        assertTrue(parity.allEqual)
        assertEquals(AssistantPersona.entries.size, parity.profiles.size)
        parity.profiles.forEach { profile ->
            assertTrue(profile.supportsCameraVision)
            assertTrue(profile.supportsHandTracking)
            assertTrue(profile.supportsUnifiedAgentEngine)
            assertTrue(profile.supportsIntegratedBrowser)
        }
    }
}
