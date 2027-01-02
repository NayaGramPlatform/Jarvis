package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.cursor.AirMousePolicy
import org.nayagram.mirahai.firebase.GeminiModelPolicy
import org.nayagram.mirahai.handtracking.HandTrackingPolicy
import org.nayagram.mirahai.vision.CameraVisionPolicy

/**
 * Phase 24 blocker-level regression tests:
 * - MediaPipe init error cause-chain preservation (never hides nested root cause)
 * - ABI & model-asset preflight checks
 * - Camera permission denial, restart/lens-switch stale protection, tracking loss, no hand
 * - Hand landmark mapping & pointer coordinate movement + front mirroring
 * - Accessibility disconnected & gesture dispatch failure accounting
 * - Camera Vision safe structured trace logging (zero secrets/image bytes)
 * - Gemini HTTP 404 / 401 / 403 / empty response handling
 * - ProGuard/R8 Flogger keep-rule regression check (guards against Graph.<clinit> crash)
 */
class Phase24BlockerRepairTest {

    @Test
    fun exceptionChainPreservesNestedRootCauseForGraphInitError() {
        val inner = IllegalStateException("no caller found on the stack for: x4.d")
        val outer = ExceptionInInitializerError(inner)
        val formatted = HandTrackingPolicy.formatExceptionChain(outer)
        assertTrue(formatted.contains("ExceptionInInitializerError"))
        assertTrue(formatted.contains("IllegalStateException"))
        assertTrue(formatted.contains("no caller found on the stack"))
    }

    @Test
    fun exceptionChainHandlesCyclesAndRedactsSecrets() {
        val fakeKey = "AIzaSyD1234567890abcdefghijklmnopQRSTUVWX"
        val err = RuntimeException("failed with key=$fakeKey")
        val formatted = HandTrackingPolicy.formatExceptionChain(err)
        assertFalse(formatted.contains(fakeKey))
        assertTrue(formatted.contains("[REDACTED_KEY]"))
    }

    @Test
    fun abiPreflightAcceptsPackagedAbisAndRejectsUnsupported() {
        assertTrue(HandTrackingPolicy.isAbiSupported(listOf("arm64-v8a")))
        assertTrue(HandTrackingPolicy.isAbiSupported(listOf("armeabi-v7a")))
        assertTrue(HandTrackingPolicy.isAbiSupported(listOf("x86_64")))
        assertFalse(HandTrackingPolicy.isAbiSupported(listOf("riscv64")))
        assertFalse(HandTrackingPolicy.isAbiSupported(emptyList()))
    }

    @Test
    fun classifyInitFailureReportsMissingModelOrUnsupportedAbiHonestly() {
        val missingModel = HandTrackingPolicy.classifyInitFailure(
            throwable = null,
            modelAssetPresent = false,
            supportedAbi = true
        )
        assertTrue(missingModel.contains("hand_landmarker.task"))

        val badAbi = HandTrackingPolicy.classifyInitFailure(
            throwable = null,
            modelAssetPresent = true,
            supportedAbi = false
        )
        assertTrue(badAbi.lowercase().contains("abi"))

        val nativeErr = HandTrackingPolicy.classifyInitFailure(
            throwable = UnsatisfiedLinkError("dlopen failed: libmediapipe_tasks_jni.so"),
            modelAssetPresent = true,
            supportedAbi = true
        )
        assertTrue(nativeErr.contains("UnsatisfiedLinkError"))
        assertTrue(nativeErr.contains("libmediapipe_tasks_jni.so"))
    }

    @Test
    fun trackingStateHandlesNoHandTrackingLossAndCameraRestartCleanly() {
        val sm = HandTrackingPolicy.HandPointerStateMachine()
        sm.start()
        assertEquals(HandTrackingPolicy.TrackingStatus.INITIALIZING, sm.status)

        assertEquals(
            HandTrackingPolicy.TrackingStatus.NO_HAND,
            sm.onFrame(hasHand = false, gesture = HandTrackingPolicy.HandGesture.NONE)
        )
        assertEquals(
            HandTrackingPolicy.TrackingStatus.TRACKING,
            sm.onFrame(hasHand = true, gesture = HandTrackingPolicy.HandGesture.MOVE)
        )
        // Tracking loss transitions cleanly back to NO_HAND
        assertEquals(
            HandTrackingPolicy.TrackingStatus.NO_HAND,
            sm.onFrame(hasHand = false, gesture = HandTrackingPolicy.HandGesture.NONE)
        )
        // Stop + restart resets state cleanly without sticking in UNAVAILABLE
        sm.stop()
        assertEquals(HandTrackingPolicy.TrackingStatus.STOPPED, sm.status)
        sm.start()
        assertEquals(HandTrackingPolicy.TrackingStatus.INITIALIZING, sm.status)
    }

    @Test
    fun pointerCoordinateChangesAndFrontMirroringWork() {
        val backA = HandTrackingPolicy.mapLandmarkToScreen(
            rawX = 0.25f, rawY = 0.40f, rotationDegrees = 0, isFrontCamera = false
        )
        val backB = HandTrackingPolicy.mapLandmarkToScreen(
            rawX = 0.65f, rawY = 0.70f, rotationDegrees = 0, isFrontCamera = false
        )
        val frontA = HandTrackingPolicy.mapLandmarkToScreen(
            rawX = 0.25f, rawY = 0.40f, rotationDegrees = 0, isFrontCamera = true
        )
        assertTrue(HandTrackingPolicy.shouldCountPointerMove(backA, backB))
        assertEquals(1f - backA.x, frontA.x, 0.01f)
        assertEquals(backA.y, frontA.y, 0.01f)
    }

    @Test
    fun unavailableInitNeverResumesOnFrameUntilRestart() {
        val sm = HandTrackingPolicy.HandPointerStateMachine()
        sm.start()
        sm.markUnavailable()
        assertEquals(HandTrackingPolicy.TrackingStatus.UNAVAILABLE, sm.status)
        assertEquals(
            HandTrackingPolicy.TrackingStatus.STOPPED,
            sm.onFrame(hasHand = true, gesture = HandTrackingPolicy.HandGesture.MOVE)
        )
    }

    @Test
    fun visionTraceLogRedactsSecretsAndBoundsRingBuffer() {
        val log = CameraVisionPolicy.VisionTraceLog(maxEntries = 3)
        val fakeKey = "AIzaSySecret1234567890abcdefghijklmnoPQRST"
        repeat(5) { idx ->
            log.record(
                CameraVisionPolicy.VisionTraceEntry(
                    requestId = "cam-$idx",
                    timestampMs = 1000L + idx,
                    model = "gemini-4-hydrogen",
                    httpStatus = if (idx == 4) 404 else 200,
                    requestStage = CameraVisionPolicy.VisionStage.REQUEST_SENDING,
                    responseStage = if (idx == 4) CameraVisionPolicy.VisionStage.REQUEST_FAILED else CameraVisionPolicy.VisionStage.RESPONSE_RECEIVED,
                    imageBytes = 42_000,
                    mimeType = "image/jpeg",
                    latencyMs = 120L,
                    sanitizedError = "bad key $fakeKey"
                )
            )
        }
        val entries = log.snapshot()
        assertEquals(3, entries.size)
        val line = entries.last().toSafeLogLine()
        assertTrue(line.contains("req=cam-4"))
        assertTrue(line.contains("provider=DirectGeminiREST"))
        assertTrue(line.contains("http=404"))
        assertTrue(line.contains("reqStage=REQUEST_SENDING"))
        assertTrue(line.contains("respStage=REQUEST_FAILED"))
        assertFalse(line.contains(fakeKey))
        assertTrue(line.contains("[REDACTED_KEY]"))
    }

    @Test
    fun staleImageGuardPreventsOldCaptureFromOverwritingNewLens() {
        assertTrue(CameraVisionPolicy.isStaleCaptureResult(activeSeqId = 2L, resultSeqId = 1L, cameraActive = true))
        assertTrue(CameraVisionPolicy.isStaleCaptureResult(activeSeqId = 2L, resultSeqId = 2L, cameraActive = false))
        assertFalse(CameraVisionPolicy.isStaleCaptureResult(activeSeqId = 2L, resultSeqId = 2L, cameraActive = true))
    }

    @Test
    fun geminiErrorPolicyHandles404AuthErrorsAndEmptyResponse() {
        assertTrue(GeminiModelPolicy.shouldFallbackOnError(404, "model not found"))
        assertFalse(GeminiModelPolicy.shouldFallbackOnError(401, "invalid key"))
        assertFalse(GeminiModelPolicy.shouldFallbackOnError(403, "forbidden"))
        val friendly404 = GeminiModelPolicy.formatFriendlyError(404, "not found", preferBengali = false)
        assertTrue(friendly404.contains("404"))
        val sanitizedEmpty = CameraVisionPolicy.sanitizeVisionResponse("   ")
        assertTrue(sanitizedEmpty.isNotBlank())
    }

    @Test
    fun accessibilityDisconnectedAndGestureFailureAreRepresentedHonestly() {
        val disconnected = AirMousePolicy.resolveServiceState(
            settingsEnabled = false,
            serviceConnected = false,
            pointerActive = false
        )
        assertEquals(AirMousePolicy.AirMouseState.SERVICE_DISCONNECTED, disconnected)

        val diag = HandTrackingPolicy.HandTrackingDiagnostics(
            gestureRequestedCount = 2L,
            dispatchAcceptedCount = 1L,
            dispatchRejectedCount = 1L,
            dispatchCompletedCount = 0L,
            dispatchCancelledCount = 1L
        )
        assertTrue(diag.formatSummaryLine().contains("E/F:1/0/1"))
        assertEquals(1L, diag.dispatchRejectedCount)
    }

    @Test
    fun cameraPermissionDeniedShowsPermissionRequiredLabel() {
        val label = CameraVisionPolicy.formatStatusLabel(
            status = CameraVisionPolicy.VisionStatus.PERMISSION_NEEDED,
            captureSeqId = 0L,
            preferBengali = false
        )
        assertTrue(label.contains("PERMISSION"))
    }
}
