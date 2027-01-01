package org.nayagram.mirahai.cursor

/**
 * Pure-JVM configuration, visual theme palette, 7-state lifecycle, trackpad math,
 * and safety gating for Mirah AirMouse (Phases 21 & 22) — human-controlled
 * system-wide pointer with floating handle, trackpad, sparkling click-in-place FX,
 * synthesized click sound, and user-authorized Accessibility gesture dispatch.
 */
object AirMousePolicy {

    const val BRAND_NAME = "Mirah AirMouse"
    const val DEFAULT_TAP_COOLDOWN_MS = 220L
    const val TAP_DURATION_MS = 65L
    const val DEFAULT_SWIPE_DURATION_MS = 260L
    const val LONG_PRESS_DURATION_MS = 650L
    const val SCROLL_DURATION_MS = 320L
    const val SCROLL_DISTANCE_FRACTION = 0.28f
    const val GESTURE_WATCHDOG_TIMEOUT_MS = 2600L
    const val PANEL_CLEAR_DELAY_MS = 75L
    const val PANEL_RESTORE_DELAY_MS = 240L
    const val OVERLAY_HIT_PADDING_PX = 16
    const val MIN_NORM = 0.02f
    const val MAX_NORM = 0.98f

    enum class AirMouseState(val displayLabel: String, val banglaLabel: String) {
        SERVICE_DISCONNECTED("SERVICE DISCONNECTED", "অ্যাক্সেসিবিলিটি বন্ধ"),
        CONNECTING("CONNECTING", "সংযুক্ত হচ্ছে…"),
        READY("READY", "প্রস্তুত"),
        POINTER_ACTIVE("POINTER ACTIVE", "পয়েন্টার সক্রিয়"),
        GESTURE_RUNNING("GESTURE RUNNING", "অ্যাকশন চলছে…"),
        PAUSED("PAUSED", "বিরতি"),
        ACTION_FAILED("ACTION FAILED", "অ্যাকশন ব্যর্থ")
    }

    enum class Sensitivity(
        val id: String,
        val displayName: String,
        val banglaLabel: String,
        val multiplier: Float
    ) {
        GENTLE("GENTLE", "Gentle", "ধীর", 0.85f),
        BALANCED("BALANCED", "Balanced", "সুষম", 1.25f),
        FAST("FAST", "Fast", "দ্রুত", 1.75f);

        companion object {
            fun fromId(raw: String?): Sensitivity =
                entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: BALANCED
        }
    }

    enum class SparkleTheme(
        val id: String,
        val displayName: String,
        val banglaLabel: String,
        val primaryRgb: Long,
        val secondaryRgb: Long,
        val sparkleRgb: Long
    ) {
        STARLIGHT_CYAN(
            id = "STARLIGHT_CYAN",
            displayName = "Starlight Cyan",
            banglaLabel = "স্টারলাইট সায়ান",
            primaryRgb = 0xFF06B6D4,
            secondaryRgb = 0xFF2563EB,
            sparkleRgb = 0xFFE0F2FE
        ),
        AURORA_EMERALD(
            id = "AURORA_EMERALD",
            displayName = "Aurora Emerald",
            banglaLabel = "অরোরা এমারেল্ড",
            primaryRgb = 0xFF10B981,
            secondaryRgb = 0xFF0EA5E9,
            sparkleRgb = 0xFFD1FAE5
        ),
        SOLAR_GOLD(
            id = "SOLAR_GOLD",
            displayName = "Solar Gold",
            banglaLabel = "সোলার গোল্ড",
            primaryRgb = 0xFFF59E0B,
            secondaryRgb = 0xFFEC4899,
            sparkleRgb = 0xFFFEF3C7
        ),
        NEON_VIOLET(
            id = "NEON_VIOLET",
            displayName = "Neon Violet",
            banglaLabel = "নিয়ন ভায়োলেট",
            primaryRgb = 0xFF8B5CF6,
            secondaryRgb = 0xFF06B6D4,
            sparkleRgb = 0xFFF3E8FF
        );

        companion object {
            fun fromId(raw: String?): SparkleTheme =
                entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: STARLIGHT_CYAN
        }
    }

    enum class CursorSize(
        val id: String,
        val displayName: String,
        val scaleFactor: Float
    ) {
        COMPACT("COMPACT", "Compact", 0.85f),
        STANDARD("STANDARD", "Standard", 1.05f),
        LARGE("LARGE", "Large", 1.30f);

        companion object {
            fun fromId(raw: String?): CursorSize =
                entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: STANDARD
        }
    }

    /** Computes the truthful AirMouse lifecycle state from actual Android service signals. */
    fun resolveServiceState(
        settingsEnabled: Boolean,
        serviceConnected: Boolean,
        pointerActive: Boolean,
        gestureRunning: Boolean = false,
        paused: Boolean = false,
        lastActionFailed: Boolean = false
    ): AirMouseState = when {
        !settingsEnabled && !serviceConnected -> AirMouseState.SERVICE_DISCONNECTED
        settingsEnabled && !serviceConnected -> AirMouseState.CONNECTING
        paused -> AirMouseState.PAUSED
        gestureRunning -> AirMouseState.GESTURE_RUNNING
        lastActionFailed -> AirMouseState.ACTION_FAILED
        pointerActive -> AirMouseState.POINTER_ACTIVE
        else -> AirMouseState.READY
    }

    /**
     * Converts relative finger motion on the floating trackpad into clamped normalized
     * screen coordinates. Keeps the pointer smooth, predictable, and strictly inside bounds.
     */
    fun applyRelativeDelta(
        currentNormX: Float,
        currentNormY: Float,
        deltaPxX: Float,
        deltaPxY: Float,
        trackpadWidthPx: Float,
        trackpadHeightPx: Float,
        sensitivity: Sensitivity = Sensitivity.BALANCED
    ): Pair<Float, Float> {
        val safeW = trackpadWidthPx.coerceAtLeast(1f)
        val safeH = trackpadHeightPx.coerceAtLeast(1f)
        val nextX = currentNormX + (deltaPxX / safeW) * sensitivity.multiplier
        val nextY = currentNormY + (deltaPxY / safeH) * sensitivity.multiplier
        return clampNormalized(nextX) to clampNormalized(nextY)
    }

    /** Resolves exact click-in-place screen pixels from normalized pointer coordinates. */
    fun resolveClickPixels(
        normX: Float,
        normY: Float,
        screenWidthPx: Float,
        screenHeightPx: Float
    ): Pair<Float, Float> {
        val w = screenWidthPx.coerceAtLeast(1f)
        val h = screenHeightPx.coerceAtLeast(1f)
        val px = (clampNormalized(normX) * w).coerceIn(1f, (w - 1f).coerceAtLeast(1f))
        val py = (clampNormalized(normY) * h).coerceIn(1f, (h - 1f).coerceAtLeast(1f))
        return px to py
    }

    /** Computes safe start/end normalized coordinates for a real vertical scroll gesture. */
    fun computeScrollEndpoints(
        anchorNormX: Float,
        anchorNormY: Float,
        scrollDown: Boolean
    ): Pair<Pair<Float, Float>, Pair<Float, Float>> {
        val x = clampNormalized(anchorNormX)
        val halfSpan = SCROLL_DISTANCE_FRACTION / 2f
        val centerY = anchorNormY.coerceIn(0.24f, 0.76f)
        return if (scrollDown) {
            // Finger slides UP to scroll content DOWN.
            (x to clampNormalized(centerY + halfSpan)) to (x to clampNormalized(centerY - halfSpan))
        } else {
            // Finger slides DOWN to scroll content UP.
            (x to clampNormalized(centerY - halfSpan)) to (x to clampNormalized(centerY + halfSpan))
        }
    }

    /**
     * Returns true when a proposed tap coordinate falls inside the given floating controller rect,
     * so the controller can briefly dodge or hide while dispatching the real gesture underneath.
     */
    fun isPointInsideRect(
        px: Float,
        py: Float,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        paddingPx: Int = 0
    ): Boolean =
        px >= (left - paddingPx) &&
            px <= (right + paddingPx) &&
            py >= (top - paddingPx) &&
            py <= (bottom + paddingPx)

    /** Returns true when Accessibility rebind should automatically restore the floating AirMouse overlay. */
    fun shouldAutoRestoreOverlay(
        floatingCursorEnabled: Boolean,
        airMouseRequested: Boolean,
        serviceConnected: Boolean
    ): Boolean = floatingCursorEnabled && airMouseRequested && serviceConnected

    /**
     * Fail-closed guard before dispatching a real system tap via Android's
     * user-authorized AccessibilityService. Prevents accidental double taps
     * and guarantees zero gesture dispatch while paused or unauthorized.
     */
    fun isGestureDispatchAllowed(
        accessibilityEnabled: Boolean,
        systemGesturesEnabled: Boolean,
        isUserPaused: Boolean,
        lastTapMs: Long,
        nowMs: Long,
        cooldownMs: Long = DEFAULT_TAP_COOLDOWN_MS
    ): Boolean {
        if (!accessibilityEnabled || !systemGesturesEnabled || isUserPaused) return false
        if (lastTapMs > 0L && nowMs >= lastTapMs && (nowMs - lastTapMs) < cooldownMs) return false
        return true
    }

    fun isLongPressDispatchAllowed(
        accessibilityEnabled: Boolean,
        systemGesturesEnabled: Boolean,
        isUserPaused: Boolean,
        gestureRunning: Boolean
    ): Boolean = accessibilityEnabled && systemGesturesEnabled && !isUserPaused && !gestureRunning

    fun isScrollDispatchAllowed(
        accessibilityEnabled: Boolean,
        systemGesturesEnabled: Boolean,
        isUserPaused: Boolean,
        gestureRunning: Boolean
    ): Boolean = accessibilityEnabled && systemGesturesEnabled && !isUserPaused && !gestureRunning

    fun isDragDispatchAllowed(
        accessibilityEnabled: Boolean,
        systemGesturesEnabled: Boolean,
        isUserPaused: Boolean
    ): Boolean = accessibilityEnabled && systemGesturesEnabled && !isUserPaused

    fun clampNormalized(v: Float): Float =
        if (v.isNaN() || v.isInfinite()) 0.5f else v.coerceIn(MIN_NORM, MAX_NORM)
}
