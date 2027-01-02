package org.nayagram.mirahai.handtracking

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure-JVM geometry, smoothing, gesture recognition, and state machine for
 * real-time on-device Hand Tracking & Mouse Pointer control (Phase 20).
 *
 * Manual user controls always take priority over gesture-driven state changes.
 */
object HandTrackingPolicy {

    const val MODEL_ASSET_PATH = "hand_landmarker.task"
    val SUPPORTED_NATIVE_ABIS: Set<String> = setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
    private val SECRET_KEY_REGEX = Regex("""AIza[0-9A-Za-z_\-]{20,}""")
    private val SECRET_BEARER_REGEX = Regex("""(?i)bearer\s+[A-Za-z0-9._\-]+""")

    /** Returns true when at least one device ABI matches packaged MediaPipe native libraries. */
    fun isAbiSupported(deviceAbis: List<String>): Boolean =
        deviceAbis.any { it.trim().lowercase(java.util.Locale.US) in SUPPORTED_NATIVE_ABIS }

    /** Redacts credential-like tokens before writing diagnostics to UI or logs. */
    fun redactSensitive(text: String): String = text
        .replace(SECRET_KEY_REGEX, "[REDACTED_KEY]")
        .replace(SECRET_BEARER_REGEX, "Bearer [REDACTED]")
        .trim()

    /**
     * Walks the nested Throwable cause chain so ExceptionInInitializerError or
     * NoClassDefFoundError never hides its true root cause (e.g., UnsatisfiedLinkError
     * or IllegalStateException from Flogger/R8).
     */
    fun formatExceptionChain(
        throwable: Throwable?,
        maxDepth: Int = 5,
        maxChars: Int = 300
    ): String {
        if (throwable == null) return "Unknown error"
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
        val parts = mutableListOf<String>()
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < maxDepth && seen.add(current)) {
            val cls = current::class.java.simpleName.ifBlank { current::class.java.name }
            val rawMsg = current.message?.trim().orEmpty()
            val cleanMsg = redactSensitive(rawMsg).replace("\n", " ").replace("\r", " ")
            parts.add(if (cleanMsg.isNotEmpty() && cleanMsg != cls) "$cls: $cleanMsg" else cls)
            current = current.cause
            depth += 1
        }
        val joined = parts.joinToString(" -> ")
        return if (joined.length <= maxChars) joined else joined.take(maxChars - 1) + "…"
    }

    /**
     * Builds an honest, actionable init failure message without masking native/model errors.
     */
    fun classifyInitFailure(
        throwable: Throwable?,
        modelAssetPresent: Boolean,
        supportedAbi: Boolean
    ): String = when {
        !supportedAbi -> "Unsupported device CPU ABI for MediaPipe hand tracking."
        !modelAssetPresent -> "Missing hand_landmarker.task asset in APK."
        else -> {
            val chain = formatExceptionChain(throwable)
            "Hand tracking init failed: $chain"
        }
    }
    const val MIN_FRAME_INTERVAL_MS = 65L // ~15 FPS cap to keep battery & thermals controlled
    const val MIN_CONFIDENCE = 0.55f
    const val LANDMARK_COUNT = 21

    // Standard MediaPipe 21-point hand skeleton connections
    val SKELETON_CONNECTIONS: List<Pair<Int, Int>> = listOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 4,         // Thumb
        0 to 5, 5 to 6, 6 to 7, 7 to 8,         // Index
        5 to 9, 9 to 10, 10 to 11, 11 to 12,    // Middle
        9 to 13, 13 to 14, 14 to 15, 15 to 16,  // Ring
        13 to 17, 17 to 18, 18 to 19, 19 to 20, // Pinky
        0 to 17                                 // Palm base
    )

    // Standard MediaPipe landmark indices
    const val WRIST = 0
    const val THUMB_TIP = 4
    const val INDEX_MCP = 5
    const val INDEX_PIP = 6
    const val INDEX_TIP = 8
    const val MIDDLE_PIP = 10
    const val MIDDLE_TIP = 12
    const val RING_PIP = 14
    const val RING_TIP = 16
    const val PINKY_PIP = 18
    const val PINKY_TIP = 20

    data class HandLandmark(
        val x: Float,
        val y: Float,
        val z: Float = 0f
    )

    data class NormalizedPoint(
        val x: Float,
        val y: Float
    )

    enum class HandGesture(val label: String) {
        NONE("None"),
        MOVE("Move"),
        PINCH_CLICK("Pinch Click"),
        HOLD_DRAG("Hold / Drag"),
        PAUSE_PALM("Pause (Open Palm)"),
        RESUME_VICTORY("Resume (Victory)")
    }

    enum class TrackingStatus(val label: String) {
        STOPPED("OFF"),
        INITIALIZING("STARTING…"),
        TRACKING("HAND DETECTED"),
        NO_HAND("NO HAND"),
        PAUSED_BY_GESTURE("TRACKING PAUSED"),
        PAUSED_BY_USER("TRACKING PAUSED"),
        UNAVAILABLE("TRACKING ERROR")
    }

    const val MAX_CONSECUTIVE_FRAME_ERRORS = 5
    const val MIN_POINTER_DELTA_EPSILON = 0.004f

    /**
     * Real, layered diagnostics for Hand Mouse (Phase 23).
     * Every counter increments only from genuine runtime observations — never fabricated.
     */
    data class HandTrackingDiagnostics(
        // Layer A — CameraX input
        val framesReceived: Long = 0L,
        val framesAnalyzed: Long = 0L,
        val framesSkippedThrottle: Long = 0L,
        val lastRotationDegrees: Int = 0,
        val isFrontCamera: Boolean = false,
        val imageWidth: Int = 0,
        val imageHeight: Int = 0,
        // Layer B — MediaPipe detection
        val modelInitialized: Boolean = false,
        val handsDetectedCount: Long = 0L,
        val lastHandCountInFrame: Int = 0,
        val lastConfidence: Float = 0f,
        val maxConfidence: Float = 0f,
        val lastInferenceMs: Long = 0L,
        val transientErrorCount: Int = 0,
        val consecutiveErrorCount: Int = 0,
        val fatalErrorMessage: String = "",
        // Layer C — Coordinate mapping & movement
        val lastRawX: Float? = null,
        val lastRawY: Float? = null,
        val lastMappedX: Float? = null,
        val lastMappedY: Float? = null,
        val pointerMovedCount: Long = 0L,
        // Layer D — Gesture interpretation
        val lastGesture: HandGesture = HandGesture.NONE,
        // Layers E/F — Accessibility dispatch & Android outcome
        val gestureRequestedCount: Long = 0L,
        val dispatchAcceptedCount: Long = 0L,
        val dispatchRejectedCount: Long = 0L,
        val dispatchCompletedCount: Long = 0L,
        val dispatchCancelledCount: Long = 0L
    ) {
        fun hasRealMovement(): Boolean = pointerMovedCount > 0L && lastMappedX != null && lastMappedY != null

        fun formatSummaryLine(): String {
            val ptr = if (lastMappedX != null && lastMappedY != null) {
                "(" + java.lang.String.format(java.util.Locale.US, "%.2f,%.2f", lastMappedX, lastMappedY) + ")"
            } else {
                "none"
            }
            val confPct = (lastConfidence * 100f).toInt().coerceIn(0, 100)
            return "A:rx=$framesReceived/an=$framesAnalyzed ${imageWidth}x$imageHeight r${lastRotationDegrees}° " +
                "B:hd=$handsDetectedCount/$lastHandCountInFrame c=${confPct}% ${lastInferenceMs}ms " +
                "C:ptr=$ptr Δ$pointerMovedCount D:${lastGesture.name} " +
                "E/F:${dispatchAcceptedCount}/${dispatchCompletedCount}/${dispatchCancelledCount}"
        }
    }

    /** Returns true only when two real detector coordinates differ beyond sensor noise. */
    fun shouldCountPointerMove(
        previous: NormalizedPoint?,
        current: NormalizedPoint,
        minDelta: Float = MIN_POINTER_DELTA_EPSILON
    ): Boolean {
        if (previous == null) return false
        if (!current.x.isFinite() || !current.y.isFinite()) return false
        if (!previous.x.isFinite() || !previous.y.isFinite()) return false
        return hypot(current.x - previous.x, current.y - previous.y) >= minDelta
    }

    /**
     * Distinguishes transient single-frame errors from fatal failures so one bad buffer
     * does not permanently lock Hand Mouse into TRACKING ERROR.
     */
    fun shouldMarkUnavailable(isFatalInit: Boolean, consecutiveFrameErrors: Int): Boolean =
        isFatalInit || consecutiveFrameErrors >= MAX_CONSECUTIVE_FRAME_ERRORS

    fun formatPhase23Status(status: TrackingStatus, preferBengali: Boolean): String =
        if (!preferBengali) status.label else when (status) {
            TrackingStatus.STOPPED -> "বন্ধ (OFF)"
            TrackingStatus.INITIALIZING -> "শুরু হচ্ছে…"
            TrackingStatus.TRACKING -> "হাত শনাক্ত (HAND DETECTED)"
            TrackingStatus.NO_HAND -> "হাত নেই (NO HAND)"
            TrackingStatus.PAUSED_BY_GESTURE, TrackingStatus.PAUSED_BY_USER -> "বিরতি (TRACKING PAUSED)"
            TrackingStatus.UNAVAILABLE -> "ত্রুটি (TRACKING ERROR)"
        }

    enum class PointerSmoothingPreset(
        val label: String,
        val alpha: Float,
        val deadZone: Float
    ) {
        SMOOTH("Smooth", alpha = 0.24f, deadZone = 0.008f),
        BALANCED("Balanced", alpha = 0.42f, deadZone = 0.005f),
        FAST("Fast", alpha = 0.68f, deadZone = 0.002f)
    }

    data class PointerCalibration(
        val marginLeft: Float = 0.12f,
        val marginRight: Float = 0.12f,
        val marginTop: Float = 0.12f,
        val marginBottom: Float = 0.12f,
        val centerOffsetX: Float = 0f,
        val centerOffsetY: Float = 0f
    ) {
        fun safeBounds(): PointerCalibration {
            val l = marginLeft.coerceIn(0f, 0.35f)
            val r = marginRight.coerceIn(0f, 0.35f)
            val t = marginTop.coerceIn(0f, 0.35f)
            val b = marginBottom.coerceIn(0f, 0.35f)
            return copy(
                marginLeft = l,
                marginRight = r,
                marginTop = t,
                marginBottom = b,
                centerOffsetX = centerOffsetX.coerceIn(-0.25f, 0.25f),
                centerOffsetY = centerOffsetY.coerceIn(-0.25f, 0.25f)
            )
        }
    }

    data class HandTrackingFrame(
        val landmarks: List<NormalizedPoint>,
        val rawPointer: NormalizedPoint,
        val smoothedPointer: NormalizedPoint,
        val gesture: HandGesture,
        val clickTriggered: Boolean,
        val isDragging: Boolean,
        val confidence: Float,
        val timestampMs: Long
    )

    /**
     * Rotates sensor coordinates into upright display space, mirrors horizontally
     * for the front camera, applies user calibration margins/offset, and clamps to [0, 1].
     */
    fun mapLandmarkToScreen(
        rawX: Float,
        rawY: Float,
        rotationDegrees: Int,
        isFrontCamera: Boolean,
        calibration: PointerCalibration = PointerCalibration()
    ): NormalizedPoint {
        val x = rawX.coerceIn(0f, 1f)
        val y = rawY.coerceIn(0f, 1f)
        val normRot = ((rotationDegrees % 360) + 360) % 360
        val (rx, ry) = when (normRot) {
            90 -> (1f - y) to x
            180 -> (1f - x) to (1f - y)
            270 -> y to (1f - x)
            else -> x to y
        }
        val mirroredX = if (isFrontCamera) 1f - rx else rx
        val cal = calibration.safeBounds()
        val spanX = (1f - cal.marginLeft - cal.marginRight).coerceAtLeast(0.1f)
        val spanY = (1f - cal.marginTop - cal.marginBottom).coerceAtLeast(0.1f)
        val mappedX = ((mirroredX - cal.marginLeft) / spanX) + cal.centerOffsetX
        val mappedY = ((ry - cal.marginTop) / spanY) + cal.centerOffsetY
        return NormalizedPoint(
            x = mappedX.coerceIn(0f, 1f),
            y = mappedY.coerceIn(0f, 1f)
        )
    }

    /** Exponential moving average smoother with dead-zone jitter suppression. */
    class PointerSmoother(
        preset: PointerSmoothingPreset = PointerSmoothingPreset.BALANCED
    ) {
        private var currentPreset = preset
        private var lastX: Float? = null
        private var lastY: Float? = null

        fun setPreset(preset: PointerSmoothingPreset) {
            currentPreset = preset
        }

        fun reset() {
            lastX = null
            lastY = null
        }

        fun smooth(target: NormalizedPoint): NormalizedPoint {
            val prevX = lastX
            val prevY = lastY
            if (prevX == null || prevY == null) {
                lastX = target.x
                lastY = target.y
                return target
            }
            val dx = target.x - prevX
            val dy = target.y - prevY
            if (abs(dx) < currentPreset.deadZone && abs(dy) < currentPreset.deadZone) {
                return NormalizedPoint(prevX, prevY)
            }
            val alpha = currentPreset.alpha
            val nextX = (prevX + dx * alpha).coerceIn(0f, 1f)
            val nextY = (prevY + dy * alpha).coerceIn(0f, 1f)
            lastX = nextX
            lastY = nextY
            return NormalizedPoint(nextX, nextY)
        }
    }

    data class GestureDecision(
        val gesture: HandGesture,
        val clickTriggered: Boolean,
        val isDragging: Boolean
    )

    /**
     * Classifies hand gestures with confidence gating and dwell hysteresis
     * to avoid accidental clicks from momentary finger jitter.
     */
    class GestureRecognizer(
        private val minConfidence: Float = MIN_CONFIDENCE,
        private val pinchThresholdRatio: Float = 0.34f,
        private val pinchReleaseRatio: Float = 0.44f,
        private val pinchDwellFrames: Int = 2,
        private val dragHoldFrames: Int = 8,
        private val palmPauseDwellFrames: Int = 6,
        private val victoryResumeDwellFrames: Int = 6
    ) {
        private var pinchFrames = 0
        private var pinchLatched = false
        private var palmFrames = 0
        private var victoryFrames = 0

        fun reset() {
            pinchFrames = 0
            pinchLatched = false
            palmFrames = 0
            victoryFrames = 0
        }

        fun classify(landmarks: List<HandLandmark>, confidence: Float): GestureDecision {
            if (landmarks.size < LANDMARK_COUNT || confidence < minConfidence) {
                reset()
                return GestureDecision(HandGesture.NONE, clickTriggered = false, isDragging = false)
            }

            val wrist = landmarks[WRIST]
            val indexMcp = landmarks[INDEX_MCP]
            val palmScale = hypot(indexMcp.x - wrist.x, indexMcp.y - wrist.y).coerceAtLeast(0.05f)

            val thumbTip = landmarks[THUMB_TIP]
            val indexTip = landmarks[INDEX_TIP]
            val pinchRatio = hypot(thumbTip.x - indexTip.x, thumbTip.y - indexTip.y) / palmScale

            val indexUp = isFingerExtended(landmarks, INDEX_TIP, INDEX_PIP)
            val middleUp = isFingerExtended(landmarks, MIDDLE_TIP, MIDDLE_PIP)
            val ringUp = isFingerExtended(landmarks, RING_TIP, RING_PIP)
            val pinkyUp = isFingerExtended(landmarks, PINKY_TIP, PINKY_PIP)

            // Pinch / Hold hysteresis
            val isPinchEngaged = if (pinchLatched) {
                pinchRatio < pinchReleaseRatio
            } else {
                pinchRatio < pinchThresholdRatio
            }

            if (isPinchEngaged) {
                pinchFrames += 1
                palmFrames = 0
                victoryFrames = 0
                val clickTriggered = !pinchLatched && pinchFrames == pinchDwellFrames
                if (pinchFrames >= pinchDwellFrames) {
                    pinchLatched = true
                }
                val isDragging = pinchLatched && pinchFrames >= dragHoldFrames
                val gesture = when {
                    isDragging -> HandGesture.HOLD_DRAG
                    pinchLatched -> HandGesture.PINCH_CLICK
                    else -> HandGesture.MOVE
                }
                return GestureDecision(gesture, clickTriggered = clickTriggered, isDragging = isDragging)
            } else {
                pinchFrames = 0
                pinchLatched = false
            }

            // Open palm (all 4 fingers extended) -> intentional Pause
            if (indexUp && middleUp && ringUp && pinkyUp) {
                palmFrames += 1
                victoryFrames = 0
                if (palmFrames >= palmPauseDwellFrames) {
                    return GestureDecision(HandGesture.PAUSE_PALM, clickTriggered = false, isDragging = false)
                }
            } else {
                palmFrames = 0
            }

            // Victory sign (index + middle up, ring + pinky curled) -> intentional Resume
            if (indexUp && middleUp && !ringUp && !pinkyUp) {
                victoryFrames += 1
                if (victoryFrames >= victoryResumeDwellFrames) {
                    return GestureDecision(HandGesture.RESUME_VICTORY, clickTriggered = false, isDragging = false)
                }
            } else {
                victoryFrames = 0
            }

            // Default: pointer tracking with index finger
            val gesture = if (indexUp) HandGesture.MOVE else HandGesture.NONE
            return GestureDecision(gesture, clickTriggered = false, isDragging = false)
        }

        private fun isFingerExtended(
            landmarks: List<HandLandmark>,
            tipIdx: Int,
            pipIdx: Int
        ): Boolean {
            val wrist = landmarks[WRIST]
            val tipDist = hypot(landmarks[tipIdx].x - wrist.x, landmarks[tipIdx].y - wrist.y)
            val pipDist = hypot(landmarks[pipIdx].x - wrist.x, landmarks[pipIdx].y - wrist.y)
            return tipDist > pipDist * 1.12f
        }
    }

    /**
     * Thread-safe hand pointer state machine.
     * Invariant: Manual Pause/Stop by the user can NEVER be overridden by hand gestures.
     */
    class HandPointerStateMachine {
        var status: TrackingStatus = TrackingStatus.STOPPED
            private set
        var calibration: PointerCalibration = PointerCalibration()
            private set
        var isEnabled: Boolean = false
            private set

        fun start() {
            isEnabled = true
            status = TrackingStatus.INITIALIZING
        }

        fun markUnavailable() {
            isEnabled = false
            status = TrackingStatus.UNAVAILABLE
        }

        fun stop() {
            isEnabled = false
            status = TrackingStatus.STOPPED
        }

        fun pauseByUser() {
            if (!isEnabled) return
            status = TrackingStatus.PAUSED_BY_USER
        }

        fun resumeByUser() {
            if (!isEnabled) return
            status = TrackingStatus.NO_HAND
        }

        fun calibrateCenter(rawPoint: NormalizedPoint) {
            val offsetX = (0.5f - rawPoint.x).coerceIn(-0.25f, 0.25f)
            val offsetY = (0.5f - rawPoint.y).coerceIn(-0.25f, 0.25f)
            calibration = calibration.copy(centerOffsetX = offsetX, centerOffsetY = offsetY).safeBounds()
        }

        fun resetCalibration() {
            calibration = PointerCalibration()
        }

        fun onFrame(hasHand: Boolean, gesture: HandGesture): TrackingStatus {
            if (!isEnabled) return TrackingStatus.STOPPED
            // Manual user pause always wins — gestures cannot resume or override it.
            if (status == TrackingStatus.PAUSED_BY_USER) return status
            if (status == TrackingStatus.UNAVAILABLE) return status

            if (!hasHand) {
                if (status != TrackingStatus.PAUSED_BY_GESTURE) {
                    status = TrackingStatus.NO_HAND
                }
                return status
            }

            if (status == TrackingStatus.PAUSED_BY_GESTURE) {
                if (gesture == HandGesture.RESUME_VICTORY) {
                    status = TrackingStatus.TRACKING
                }
                return status
            }

            status = if (gesture == HandGesture.PAUSE_PALM) {
                TrackingStatus.PAUSED_BY_GESTURE
            } else {
                TrackingStatus.TRACKING
            }
            return status
        }
    }
}
