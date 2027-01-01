package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.cursor.AirMousePolicy
import org.nayagram.mirahai.firebase.GeminiModelPolicy
import org.nayagram.mirahai.vision.CameraVisionPolicy

class Phase22AirMouseAndCameraRepairTest {

    @Test
    fun airMouseSevenStateLifecycleIsTruthful() {
        assertEquals(
            AirMousePolicy.AirMouseState.SERVICE_DISCONNECTED,
            AirMousePolicy.resolveServiceState(settingsEnabled = false, serviceConnected = false, pointerActive = false)
        )
        assertEquals(
            AirMousePolicy.AirMouseState.CONNECTING,
            AirMousePolicy.resolveServiceState(settingsEnabled = true, serviceConnected = false, pointerActive = false)
        )
        assertEquals(
            AirMousePolicy.AirMouseState.READY,
            AirMousePolicy.resolveServiceState(settingsEnabled = true, serviceConnected = true, pointerActive = false)
        )
        assertEquals(
            AirMousePolicy.AirMouseState.POINTER_ACTIVE,
            AirMousePolicy.resolveServiceState(settingsEnabled = true, serviceConnected = true, pointerActive = true)
        )
        assertEquals(
            AirMousePolicy.AirMouseState.GESTURE_RUNNING,
            AirMousePolicy.resolveServiceState(
                settingsEnabled = true,
                serviceConnected = true,
                pointerActive = true,
                gestureRunning = true
            )
        )
        assertEquals(
            AirMousePolicy.AirMouseState.PAUSED,
            AirMousePolicy.resolveServiceState(
                settingsEnabled = true,
                serviceConnected = true,
                pointerActive = true,
                paused = true
            )
        )
        assertEquals(
            AirMousePolicy.AirMouseState.ACTION_FAILED,
            AirMousePolicy.resolveServiceState(
                settingsEnabled = true,
                serviceConnected = true,
                pointerActive = true,
                lastActionFailed = true
            )
        )
    }

    @Test
    fun trackpadRelativeDeltaSensitivityAndClamping() {
        val (gentleX, gentleY) = AirMousePolicy.applyRelativeDelta(
            0.5f, 0.5f, 40f, 20f, 200f, 100f, AirMousePolicy.Sensitivity.GENTLE
        )
        val (fastX, fastY) = AirMousePolicy.applyRelativeDelta(
            0.5f, 0.5f, 40f, 20f, 200f, 100f, AirMousePolicy.Sensitivity.FAST
        )
        assertTrue(fastX > gentleX)
        assertTrue(fastY > gentleY)

        val (clampedX, clampedY) = AirMousePolicy.applyRelativeDelta(
            0.9f, 0.1f, 5000f, -5000f, 200f, 100f, AirMousePolicy.Sensitivity.FAST
        )
        assertEquals(AirMousePolicy.MAX_NORM, clampedX, 0.0001f)
        assertEquals(AirMousePolicy.MIN_NORM, clampedY, 0.0001f)

        assertEquals(0.5f, AirMousePolicy.clampNormalized(Float.NaN), 0.0001f)
        assertEquals(0.5f, AirMousePolicy.clampNormalized(Float.POSITIVE_INFINITY), 0.0001f)
    }

    @Test
    fun clickInPlaceScrollAndPanelOverlapChecks() {
        val (px, py) = AirMousePolicy.resolveClickPixels(0.5f, 0.4f, 1080f, 2400f)
        assertEquals(540f, px, 0.5f)
        assertEquals(960f, py, 0.5f)

        val (downStart, downEnd) = AirMousePolicy.computeScrollEndpoints(0.5f, 0.5f, scrollDown = true)
        assertTrue(downStart.second > downEnd.second)

        val (upStart, upEnd) = AirMousePolicy.computeScrollEndpoints(0.5f, 0.5f, scrollDown = false)
        assertTrue(upStart.second < upEnd.second)

        assertTrue(AirMousePolicy.isPointInsideRect(540f, 960f, 400, 800, 700, 1100))
        assertFalse(AirMousePolicy.isPointInsideRect(120f, 120f, 400, 800, 700, 1100))
    }

    @Test
    fun longPressAndScrollGuardsFailClosed() {
        assertTrue(AirMousePolicy.isLongPressDispatchAllowed(true, true, false, false))
        assertFalse(AirMousePolicy.isLongPressDispatchAllowed(false, true, false, false))
        assertFalse(AirMousePolicy.isLongPressDispatchAllowed(true, false, false, false))
        assertFalse(AirMousePolicy.isLongPressDispatchAllowed(true, true, true, false))
        assertFalse(AirMousePolicy.isLongPressDispatchAllowed(true, true, false, true))

        assertTrue(AirMousePolicy.isScrollDispatchAllowed(true, true, false, false))
        assertFalse(AirMousePolicy.isScrollDispatchAllowed(true, true, false, true))
    }

    @Test
    fun geminiModelRoutingUsesVerifiedModelsAndExtendedFallback() {
        assertEquals(
            listOf("gemini-helium", "gemini-3.5-flash-lite", "gemini-4-hydrogen"),
            GeminiModelPolicy.IMAGE_AND_TEXT_MODELS
        )
        assertTrue(GeminiModelPolicy.shouldFallbackOnError(404, "not found"))
        assertTrue(GeminiModelPolicy.shouldFallbackOnError(503, "overloaded"))
        assertTrue(GeminiModelPolicy.shouldFallbackOnError(502, "bad gateway"))
        assertTrue(GeminiModelPolicy.shouldFallbackOnError(504, "timeout"))
        assertTrue(GeminiModelPolicy.shouldFallbackOnError(400, "Model gemini-x is not supported"))

        assertFalse(GeminiModelPolicy.shouldFallbackOnError(401, "unauthorized"))
        assertFalse(GeminiModelPolicy.shouldFallbackOnError(403, "permission denied"))
        assertFalse(GeminiModelPolicy.shouldFallbackOnError(429, "quota exceeded"))
        assertFalse(GeminiModelPolicy.shouldFallbackOnError(400, "invalid image bytes"))

        val diag = GeminiModelPolicy.formatDiagnosticSummary(
            httpCode = 404,
            triedModels = listOf("gemini-helium", "gemini-3.5-flash-lite"),
            apiMessage = "Failed with AIzaSyDUMMY_TEST_KEY_1234567890"
        )
        assertTrue(diag.contains("HTTP 404"))
        assertTrue(diag.contains("gemini-helium"))
        assertFalse(diag.contains("AIzaSyDUMMY"))
        assertTrue(diag.contains("[REDACTED_KEY]"))
    }

    @Test
    fun cameraVisionStaleGuardAndTruthfulStatusLabels() {
        assertFalse(CameraVisionPolicy.isStaleCaptureResult(activeSeqId = 3L, resultSeqId = 3L, cameraActive = true))
        assertTrue(CameraVisionPolicy.isStaleCaptureResult(activeSeqId = 4L, resultSeqId = 3L, cameraActive = true))
        assertTrue(CameraVisionPolicy.isStaleCaptureResult(activeSeqId = 3L, resultSeqId = 3L, cameraActive = false))
        assertTrue(CameraVisionPolicy.isStaleCaptureResult(activeSeqId = 3L, resultSeqId = 0L, cameraActive = true))

        assertTrue(
            CameraVisionPolicy.formatStatusLabel(
                CameraVisionPolicy.VisionStatus.ANALYSIS_COMPLETED,
                captureSeqId = 2L,
                preferBengali = false
            ).contains("#2")
        )
        assertTrue(
            CameraVisionPolicy.formatStatusLabel(
                CameraVisionPolicy.VisionStatus.PREVIEW_READY,
                captureSeqId = 0L,
                preferBengali = true
            ).contains("প্রিভিউ")
        )
    }
}
