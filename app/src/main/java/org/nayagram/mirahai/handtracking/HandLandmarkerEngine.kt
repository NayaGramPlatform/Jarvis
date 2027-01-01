package org.nayagram.mirahai.handtracking

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.io.Closeable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device MediaPipe Hand Landmarker analyzer for CameraX ImageAnalysis.
 *
 * Design guarantees:
 * - Processes frames on a single background thread capped at ~15 FPS.
 * - Uses RunningMode.IMAGE to avoid async listener races during camera switches/stop.
 * - Always recycles temporary Bitmaps and closes ImageProxy inside finally blocks.
 * - Reports UNAVAILABLE honestly if the model asset cannot be loaded (never fakes tracking).
 */
class HandLandmarkerEngine(
    context: Context,
    private val isFrontCamera: () -> Boolean,
    private val onResult: (
        frame: HandTrackingPolicy.HandTrackingFrame?,
        status: HandTrackingPolicy.TrackingStatus,
        errorMessage: String
    ) -> Unit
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

    init {
        stateMachine.start()
    }

    fun setSmoothingPreset(preset: HandTrackingPolicy.PointerSmoothingPreset) {
        synchronized(lock) { smoother.setPreset(preset) }
    }

    fun pauseByUser() {
        val status = synchronized(lock) {
            stateMachine.pauseByUser()
            stateMachine.status
        }
        onResult(null, status, "")
    }

    fun resumeByUser() {
        val status = synchronized(lock) {
            recognizer.reset()
            smoother.reset()
            stateMachine.resumeByUser()
            stateMachine.status
        }
        onResult(null, status, "")
    }

    fun calibrateToCurrentHand(): Boolean = synchronized(lock) {
        val raw = lastRawMapped ?: return false
        stateMachine.calibrateCenter(raw)
        smoother.reset()
        true
    }

    fun resetCalibration() {
        synchronized(lock) {
            stateMachine.resetCalibration()
            smoother.reset()
        }
    }

    private fun ensureInitializedLocked(): Boolean {
        if (closed.get()) return false
        if (initAttempted) return handLandmarker != null
        initAttempted = true
        return runCatching {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(HandTrackingPolicy.MODEL_ASSET_PATH)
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
            true
        }.getOrElse { err ->
            stateMachine.markUnavailable()
            onResult(
                null,
                HandTrackingPolicy.TrackingStatus.UNAVAILABLE,
                "Hand tracking model unavailable on this device (${err.message?.take(60) ?: "init error"})."
            )
            false
        }
    }

    override fun analyze(imageProxy: ImageProxy) {
        var sourceBitmap: Bitmap? = null
        var rotatedBitmap: Bitmap? = null
        try {
            if (closed.get()) return
            val now = SystemClock.elapsedRealtime()
            val shouldProcess = synchronized(lock) {
                if (stateMachine.status == HandTrackingPolicy.TrackingStatus.PAUSED_BY_USER ||
                    stateMachine.status == HandTrackingPolicy.TrackingStatus.UNAVAILABLE
                ) {
                    false
                } else if (now - lastProcessedMs < HandTrackingPolicy.MIN_FRAME_INTERVAL_MS) {
                    false
                } else {
                    lastProcessedMs = now
                    true
                }
            }
            if (!shouldProcess) return

            val landmarker = synchronized(lock) {
                if (!ensureInitializedLocked()) return
                handLandmarker ?: return
            }

            val rawBmp = imageProxy.toBitmap()
            sourceBitmap = rawBmp
            val rotation = imageProxy.imageInfo.rotationDegrees
            val uprightBmp = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true).also {
                    rotatedBitmap = it
                }
            } else {
                rawBmp
            }

            val mpImage = BitmapImageBuilder(uprightBmp).build()
            val result = landmarker.detect(mpImage)
            if (closed.get()) return

            val handList = result.landmarks().firstOrNull()
            if (handList.isNullOrEmpty() || handList.size < HandTrackingPolicy.LANDMARK_COUNT) {
                val nextStatus = synchronized(lock) {
                    lastRawMapped = null
                    recognizer.reset()
                    stateMachine.onFrame(hasHand = false, gesture = HandTrackingPolicy.HandGesture.NONE)
                }
                onResult(null, nextStatus, "")
                return
            }

            val confidence = result.handednesses()
                .firstOrNull()
                ?.firstOrNull()
                ?.score()
                ?.coerceIn(0f, 1f)
                ?: 0.7f

            val front = isFrontCamera()
            val rawLandmarks = handList.map { lm ->
                HandTrackingPolicy.HandLandmark(lm.x(), lm.y(), lm.z())
            }
            // Upright bitmap already absorbed rotationDegrees, so screen mapping passes rotation = 0
            // and applies front-camera mirroring + user calibration cleanly.
            val frame = synchronized(lock) {
                val decision = recognizer.classify(rawLandmarks, confidence)
                val nextStatus = stateMachine.onFrame(hasHand = true, gesture = decision.gesture)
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
                val indexTip = displayPoints[HandTrackingPolicy.INDEX_TIP]
                lastRawMapped = HandTrackingPolicy.mapLandmarkToScreen(
                    rawX = rawLandmarks[HandTrackingPolicy.INDEX_TIP].x,
                    rawY = rawLandmarks[HandTrackingPolicy.INDEX_TIP].y,
                    rotationDegrees = 0,
                    isFrontCamera = front,
                    calibration = HandTrackingPolicy.PointerCalibration()
                )
                val smoothed = if (nextStatus == HandTrackingPolicy.TrackingStatus.TRACKING) {
                    smoother.smooth(indexTip)
                } else {
                    smoother.reset()
                    indexTip
                }
                Pair(
                    HandTrackingPolicy.HandTrackingFrame(
                        landmarks = displayPoints,
                        rawPointer = indexTip,
                        smoothedPointer = smoothed,
                        gesture = decision.gesture,
                        clickTriggered = nextStatus == HandTrackingPolicy.TrackingStatus.TRACKING && decision.clickTriggered,
                        isDragging = nextStatus == HandTrackingPolicy.TrackingStatus.TRACKING && decision.isDragging,
                        confidence = confidence,
                        timestampMs = System.currentTimeMillis()
                    ),
                    nextStatus
                )
            }
            onResult(frame.first, frame.second, "")
        } catch (err: Throwable) {
            if (!closed.get()) {
                onResult(
                    null,
                    HandTrackingPolicy.TrackingStatus.UNAVAILABLE,
                    "Hand tracking error: ${err.message?.take(60) ?: "processing failed"}"
                )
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
            runCatching { handLandmarker?.close() }
            handLandmarker = null
        }
        runCatching { executor.shutdownNow() }
    }
}
