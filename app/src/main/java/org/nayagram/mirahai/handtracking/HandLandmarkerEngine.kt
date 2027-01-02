package org.nayagram.mirahai.handtracking

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.io.Closeable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * On-device MediaPipe Hand Landmarker analyzer for CameraX ImageAnalysis (Phase 23 hardened).
 *
 * Design guarantees:
 * - Processes frames on a single background thread capped at ~15 FPS using CPU delegate for
 *   predictable compatibility across Android GPU/driver stacks.
 * - Uses RunningMode.IMAGE to avoid async listener races during camera switches/stop.
 * - Separates Layers A–F in [HandTrackingPolicy.HandTrackingDiagnostics] with zero fake values.
 * - Distinguishes transient frame glitches from fatal model-init failures.
 * - Always recycles temporary Bitmaps and closes ImageProxy inside finally blocks.
 */
class HandLandmarkerEngine(
    context: Context,
    private val isFrontCamera: () -> Boolean,
    private val onResult: (
        frame: HandTrackingPolicy.HandTrackingFrame?,
        status: HandTrackingPolicy.TrackingStatus,
        errorMessage: String
    ) -> Unit,
    private val onDiagnostics: ((HandTrackingPolicy.HandTrackingDiagnostics) -> Unit)? = null
) : ImageAnalysis.Analyzer, Closeable {

    val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "mirah-hand-landmarker").apply { isDaemon = true }
    }

    private val appContext = context.applicationContext
    private val closed = AtomicBoolean(false)
    private val lock = Any()

    private val smoother = HandTrackingPolicy.PointerSmoother()
    private val recognizer = HandTrackingPolicy.GestureRecognizer()
    private val stateMachine = HandTrackingPolicy.HandPointerStateMachine()

    private var handLandmarker: HandLandmarker? = null
    private var initAttempted = false
    private var lastProcessedMs = 0L
    private var lastRawMapped: HandTrackingPolicy.NormalizedPoint? = null
    private var lastEmittedPointer: HandTrackingPolicy.NormalizedPoint? = null
    private var diagnostics = HandTrackingPolicy.HandTrackingDiagnostics()
    private var lastDiagEmitMs = 0L

    init {
        stateMachine.start()
    }

    fun diagnosticsSnapshot(): HandTrackingPolicy.HandTrackingDiagnostics = synchronized(lock) {
        diagnostics
    }

    fun recordGestureRequested() {
        val snap = synchronized(lock) {
            diagnostics = diagnostics.copy(gestureRequestedCount = diagnostics.gestureRequestedCount + 1L)
            diagnostics
        }
        onDiagnostics?.invoke(snap)
    }

    fun recordDispatchResult(accepted: Boolean) {
        val snap = synchronized(lock) {
            diagnostics = if (accepted) {
                diagnostics.copy(dispatchAcceptedCount = diagnostics.dispatchAcceptedCount + 1L)
            } else {
                diagnostics.copy(dispatchRejectedCount = diagnostics.dispatchRejectedCount + 1L)
            }
            diagnostics
        }
        onDiagnostics?.invoke(snap)
    }

    fun recordDispatchOutcome(completed: Boolean) {
        val snap = synchronized(lock) {
            diagnostics = if (completed) {
                diagnostics.copy(dispatchCompletedCount = diagnostics.dispatchCompletedCount + 1L)
            } else {
                diagnostics.copy(dispatchCancelledCount = diagnostics.dispatchCancelledCount + 1L)
            }
            diagnostics
        }
        onDiagnostics?.invoke(snap)
    }

    fun setSmoothingPreset(preset: HandTrackingPolicy.PointerSmoothingPreset) {
        synchronized(lock) { smoother.setPreset(preset) }
    }

    fun pauseByUser() {
        val (status, snap) = synchronized(lock) {
            stateMachine.pauseByUser()
            lastEmittedPointer = null
            stateMachine.status to diagnostics
        }
        onResult(null, status, "")
        onDiagnostics?.invoke(snap)
    }

    fun resumeByUser() {
        val (status, snap) = synchronized(lock) {
            recognizer.reset()
            smoother.reset()
            lastEmittedPointer = null
            stateMachine.resumeByUser()
            stateMachine.status to diagnostics
        }
        onResult(null, status, "")
        onDiagnostics?.invoke(snap)
    }

    fun calibrateToCurrentHand(): Boolean = synchronized(lock) {
        val raw = lastRawMapped ?: return false
        stateMachine.calibrateCenter(raw)
        smoother.reset()
        lastEmittedPointer = null
        true
    }

    fun resetCalibration() {
        synchronized(lock) {
            stateMachine.resetCalibration()
            smoother.reset()
            lastEmittedPointer = null
        }
    }

    private fun emitDiagnosticsThrottled(snap: HandTrackingPolicy.HandTrackingDiagnostics, force: Boolean = false) {
        val cb = onDiagnostics ?: return
        val now = SystemClock.elapsedRealtime()
        if (force || now - lastDiagEmitMs >= 200L) {
            lastDiagEmitMs = now
            cb(snap)
        }
    }

    private fun ensureInitializedLocked(): Boolean {
        if (closed.get()) return false
        if (initAttempted) return handLandmarker != null
        initAttempted = true
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val abiSupported = HandTrackingPolicy.isAbiSupported(abis)
        if (!abiSupported) {
            val detail = HandTrackingPolicy.classifyInitFailure(
                throwable = null,
                modelAssetPresent = true,
                supportedAbi = false
            ) + " ABIs=" + abis.joinToString(",")
            Log.e(LOG_TAG, detail)
            stateMachine.markUnavailable()
            diagnostics = diagnostics.copy(modelInitialized = false, fatalErrorMessage = detail)
            val snap = diagnostics
            onResult(null, HandTrackingPolicy.TrackingStatus.UNAVAILABLE, detail)
            emitDiagnosticsThrottled(snap, force = true)
            return false
        }
        val modelAssetPresent = runCatching {
            appContext.assets.open(HandTrackingPolicy.MODEL_ASSET_PATH).use { it.available() > 0 }
        }.getOrDefault(false)
        if (!modelAssetPresent) {
            val detail = HandTrackingPolicy.classifyInitFailure(
                throwable = null,
                modelAssetPresent = false,
                supportedAbi = true
            )
            Log.e(LOG_TAG, detail)
            stateMachine.markUnavailable()
            diagnostics = diagnostics.copy(modelInitialized = false, fatalErrorMessage = detail)
            val snap = diagnostics
            onResult(null, HandTrackingPolicy.TrackingStatus.UNAVAILABLE, detail)
            emitDiagnosticsThrottled(snap, force = true)
            return false
        }
        return runCatching {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(HandTrackingPolicy.MODEL_ASSET_PATH)
                .setDelegate(Delegate.CPU)
                .build()
            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setNumHands(1)
                .setMinHandDetectionConfidence(HandTrackingPolicy.MIN_CONFIDENCE)
                .setMinHandPresenceConfidence(HandTrackingPolicy.MIN_CONFIDENCE)
                .setMinTrackingConfidence(HandTrackingPolicy.MIN_CONFIDENCE)
                .build()
            handLandmarker = HandLandmarker.createFromOptions(appContext, options)
            diagnostics = diagnostics.copy(modelInitialized = true, fatalErrorMessage = "")
            Log.i(LOG_TAG, "MediaPipe HandLandmarker initialized OK (delegate=CPU, abis=" + abis.joinToString(",") + ")")
            true
        }.getOrElse { err ->
            val detail = HandTrackingPolicy.classifyInitFailure(
                throwable = err,
                modelAssetPresent = true,
                supportedAbi = true
            )
            Log.e(LOG_TAG, detail, err)
            stateMachine.markUnavailable()
            diagnostics = diagnostics.copy(
                modelInitialized = false,
                fatalErrorMessage = detail
            )
            val snap = diagnostics
            onResult(
                null,
                HandTrackingPolicy.TrackingStatus.UNAVAILABLE,
                detail
            )
            emitDiagnosticsThrottled(snap, force = true)
            false
        }
    }

    override fun analyze(imageProxy: ImageProxy) {
        var sourceBitmap: Bitmap? = null
        var rotatedBitmap: Bitmap? = null
        try {
            if (closed.get()) return
            val now = SystemClock.elapsedRealtime()
            val rotation = imageProxy.imageInfo.rotationDegrees
            val front = isFrontCamera()
            val shouldProcess = synchronized(lock) {
                diagnostics = diagnostics.copy(
                    framesReceived = diagnostics.framesReceived + 1L,
                    lastRotationDegrees = rotation,
                    isFrontCamera = front,
                    imageWidth = imageProxy.width,
                    imageHeight = imageProxy.height
                )
                when {
                    stateMachine.status == HandTrackingPolicy.TrackingStatus.PAUSED_BY_USER ||
                        stateMachine.status == HandTrackingPolicy.TrackingStatus.UNAVAILABLE -> false
                    now - lastProcessedMs < HandTrackingPolicy.MIN_FRAME_INTERVAL_MS -> {
                        diagnostics = diagnostics.copy(
                            framesSkippedThrottle = diagnostics.framesSkippedThrottle + 1L
                        )
                        false
                    }
                    else -> {
                        lastProcessedMs = now
                        true
                    }
                }
            }
            if (!shouldProcess) {
                emitDiagnosticsThrottled(diagnosticsSnapshot())
                return
            }

            val landmarker = synchronized(lock) {
                if (!ensureInitializedLocked()) return
                handLandmarker ?: return
            }

            val rawBmp = imageProxy.toBitmap()
            sourceBitmap = rawBmp
            val uprightBmp = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true).also {
                    rotatedBitmap = it
                }
            } else {
                rawBmp
            }

            val inferStart = SystemClock.elapsedRealtime()
            val mpImage = BitmapImageBuilder(uprightBmp).build()
            val result = landmarker.detect(mpImage)
            val inferMs = (SystemClock.elapsedRealtime() - inferStart).coerceAtLeast(0L)
            if (closed.get()) return

            val allHands = result.landmarks()
            val handList = allHands.firstOrNull()
            if (handList.isNullOrEmpty() || handList.size < HandTrackingPolicy.LANDMARK_COUNT) {
                val (nextStatus, snap) = synchronized(lock) {
                    lastRawMapped = null
                    lastEmittedPointer = null
                    recognizer.reset()
                    val st = stateMachine.onFrame(hasHand = false, gesture = HandTrackingPolicy.HandGesture.NONE)
                    diagnostics = diagnostics.copy(
                        framesAnalyzed = diagnostics.framesAnalyzed + 1L,
                        lastHandCountInFrame = allHands.size,
                        lastConfidence = 0f,
                        lastInferenceMs = inferMs,
                        consecutiveErrorCount = 0,
                        lastRawX = null,
                        lastRawY = null,
                        lastMappedX = null,
                        lastMappedY = null,
                        lastGesture = HandTrackingPolicy.HandGesture.NONE
                    )
                    st to diagnostics
                }
                onResult(null, nextStatus, "")
                emitDiagnosticsThrottled(snap)
                return
            }

            val confidence = result.handednesses()
                .firstOrNull()
                ?.firstOrNull()
                ?.score()
                ?.coerceIn(0f, 1f)
                ?: 0.55f

            val rawLandmarks = handList.map { lm ->
                HandTrackingPolicy.HandLandmark(lm.x(), lm.y(), lm.z())
            }
            // Upright bitmap already absorbed rotationDegrees, so screen mapping passes rotation = 0
            // and applies front-camera mirroring + user calibration cleanly.
            val (frame, nextStatus, snap) = synchronized(lock) {
                val decision = recognizer.classify(rawLandmarks, confidence)
                val st = stateMachine.onFrame(hasHand = true, gesture = decision.gesture)
                val cal = stateMachine.calibration
                val displayPoints = rawLandmarks.map { lm ->
                    HandTrackingPolicy.mapLandmarkToScreen(
                        rawX = lm.x,
                        rawY = lm.y,
                        rotationDegrees = 0,
                        isFrontCamera = front,
                        calibration = cal
                    )
                }
                val rawIndex = rawLandmarks[HandTrackingPolicy.INDEX_TIP]
                val indexTip = displayPoints[HandTrackingPolicy.INDEX_TIP]
                lastRawMapped = HandTrackingPolicy.mapLandmarkToScreen(
                    rawX = rawIndex.x,
                    rawY = rawIndex.y,
                    rotationDegrees = 0,
                    isFrontCamera = front,
                    calibration = HandTrackingPolicy.PointerCalibration()
                )
                val smoothed = if (st == HandTrackingPolicy.TrackingStatus.TRACKING) {
                    smoother.smooth(indexTip)
                } else {
                    smoother.reset()
                    indexTip
                }
                val moved = st == HandTrackingPolicy.TrackingStatus.TRACKING &&
                    HandTrackingPolicy.shouldCountPointerMove(lastEmittedPointer, smoothed)
                if (st == HandTrackingPolicy.TrackingStatus.TRACKING) {
                    lastEmittedPointer = smoothed
                }
                diagnostics = diagnostics.copy(
                    framesAnalyzed = diagnostics.framesAnalyzed + 1L,
                    handsDetectedCount = diagnostics.handsDetectedCount + 1L,
                    lastHandCountInFrame = allHands.size,
                    lastConfidence = confidence,
                    maxConfidence = max(diagnostics.maxConfidence, confidence),
                    lastInferenceMs = inferMs,
                    consecutiveErrorCount = 0,
                    lastRawX = rawIndex.x,
                    lastRawY = rawIndex.y,
                    lastMappedX = smoothed.x,
                    lastMappedY = smoothed.y,
                    pointerMovedCount = diagnostics.pointerMovedCount + if (moved) 1L else 0L,
                    lastGesture = decision.gesture
                )
                Triple(
                    HandTrackingPolicy.HandTrackingFrame(
                        landmarks = displayPoints,
                        rawPointer = indexTip,
                        smoothedPointer = smoothed,
                        gesture = decision.gesture,
                        clickTriggered = st == HandTrackingPolicy.TrackingStatus.TRACKING && decision.clickTriggered,
                        isDragging = st == HandTrackingPolicy.TrackingStatus.TRACKING && decision.isDragging,
                        confidence = confidence,
                        timestampMs = System.currentTimeMillis()
                    ),
                    st,
                    diagnostics
                )
            }
            onResult(frame, nextStatus, "")
            emitDiagnosticsThrottled(snap)
        } catch (err: Throwable) {
            if (!closed.get()) {
                val msg = HandTrackingPolicy.formatExceptionChain(err, maxDepth = 4, maxChars = 220)
                Log.e(LOG_TAG, "HandLandmarker frame error: $msg", err)
                val (status, snap) = synchronized(lock) {
                    val nextConsec = diagnostics.consecutiveErrorCount + 1
                    val fatal = HandTrackingPolicy.shouldMarkUnavailable(
                        isFatalInit = false,
                        consecutiveFrameErrors = nextConsec
                    )
                    lastEmittedPointer = null
                    diagnostics = diagnostics.copy(
                        transientErrorCount = diagnostics.transientErrorCount + 1,
                        consecutiveErrorCount = nextConsec,
                        fatalErrorMessage = if (fatal) "Repeated errors: $msg" else diagnostics.fatalErrorMessage
                    )
                    val st = if (fatal) {
                        stateMachine.markUnavailable()
                        HandTrackingPolicy.TrackingStatus.UNAVAILABLE
                    } else {
                        stateMachine.status
                    }
                    st to diagnostics
                }
                onResult(
                    null,
                    status,
                    if (status == HandTrackingPolicy.TrackingStatus.UNAVAILABLE) {
                        "Hand tracking stopped after repeated errors: $msg"
                    } else {
                        "Frame error (retrying): $msg"
                    }
                )
                emitDiagnosticsThrottled(snap, force = true)
            }
        } finally {
            rotatedBitmap?.let { bmp ->
                if (bmp !== sourceBitmap && !bmp.isRecycled) bmp.recycle()
            }
            sourceBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            runCatching { imageProxy.close() }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(lock) {
            stateMachine.stop()
            lastEmittedPointer = null
            runCatching { handLandmarker?.close() }
            handLandmarker = null
        }
        runCatching { executor.shutdownNow() }
    }

    companion object {
        private const val LOG_TAG = "MirahHand"
    }
}
