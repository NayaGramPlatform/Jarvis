package org.nayagram.mirahai.audio

import java.util.Locale

/**
 * Pure JVM policy governing Mirah AI live speech playback speed.
 *
 * Uses a natural default of 0.95x (~5% slower than raw stream tempo)
 * with pitch preserved at 1.0x via Android's native AudioTrack PlaybackParams.
 */
object SpeechSpeedPolicy {
    const val DEFAULT_RATE: Float = 0.95f
    const val MIN_RATE: Float = 0.85f
    const val MAX_RATE: Float = 1.15f
    const val NEUTRAL_PITCH: Float = 1.0f

    val PRESETS: List<Float> = listOf(0.90f, 0.95f, 1.00f, 1.05f)

    fun clamp(rate: Float): Float {
        if (!rate.isFinite()) return DEFAULT_RATE
        return rate.coerceIn(MIN_RATE, MAX_RATE)
    }

    fun formatRate(rate: Float): String {
        return String.format(Locale.US, "%.2fx", clamp(rate))
    }

    fun labelFor(rate: Float): String = when {
        clamp(rate) <= 0.91f -> "0.90x · Calm"
        clamp(rate) in 0.93f..0.97f -> "0.95x · Natural"
        clamp(rate) in 0.98f..1.02f -> "1.00x · Standard"
        else -> "1.05x · Brisk"
    }
}
