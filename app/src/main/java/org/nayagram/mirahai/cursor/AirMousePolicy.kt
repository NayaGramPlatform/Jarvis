package org.nayagram.mirahai.cursor

/**
 * Pure-JVM configuration, visual theme palette, and safety gating for
 * Mirah AirMouse (Phase 21) — human-controlled pointer with bright sparkling
 * click effects, synthesized click sound, and optional user-authorized
 * Accessibility gesture dispatch.
 */
object AirMousePolicy {

    const val BRAND_NAME = "Mirah AirMouse"
    const val DEFAULT_TAP_COOLDOWN_MS = 240L
    const val DEFAULT_SWIPE_DURATION_MS = 260L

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
            banglaLabel = "স্টারলাইট সায়ান",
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
            banglaLabel = "নিয়ন ভায়োলেট",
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

    fun isDragDispatchAllowed(
        accessibilityEnabled: Boolean,
        systemGesturesEnabled: Boolean,
        isUserPaused: Boolean
    ): Boolean = accessibilityEnabled && systemGesturesEnabled && !isUserPaused

    fun clampNormalized(v: Float): Float = v.coerceIn(0.02f, 0.98f)
}
