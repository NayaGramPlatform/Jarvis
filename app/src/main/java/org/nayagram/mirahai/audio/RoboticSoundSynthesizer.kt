package org.nayagram.mirahai.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Distinct original synthesized sound cues for Mirah AI's robotic system experience. */
enum class RoboticSoundCue(
    val id: String,
    val label: String,
    val minIntervalMs: Long,
    val isStartupCue: Boolean = false
) {
    POWER_ON("power_on", "Power On", 500L, isStartupCue = true),
    SYSTEM_BOOT("system_boot", "System Boot", 500L, isStartupCue = true),
    ELECTRONIC_STARTUP("electronic_startup", "Startup", 450L, isStartupCue = true),
    AI_CORE_ACTIVATION("ai_core", "AI Core", 450L, isStartupCue = true),
    SCANNER("scanner", "Scanner", 450L, isStartupCue = true),
    PROCESSING("processing", "Processing", 600L),
    LISTENING("listening", "Listening", 350L),
    SUCCESS("success", "Ready", 350L),
    WARNING("warning", "Warning", 500L),
    SHUTDOWN("shutdown", "Shutdown", 450L)
}

/**
 * Pure JVM 16-bit mono PCM synthesizer producing subtle, clean robotic UI sounds.
 * Zero external binary assets, zero copyright issues, smooth click-free envelopes.
 */
object RoboticSoundSynthesizer {
    const val SAMPLE_RATE = 24_000
    private const val MAX_SAFE_PEAK = 0.36 // Subtle, never startling

    fun synthesize(cue: RoboticSoundCue, volume: Float = 0.5f): ByteArray {
        val gain = (volume.coerceIn(0f, 1f) * MAX_SAFE_PEAK).toDouble()
        if (gain <= 0.0005) return ByteArray(0)
        return when (cue) {
            RoboticSoundCue.POWER_ON -> concat(
                sweep(startHz = 110.0, endHz = 290.0, durationMs = 220, gain = gain * 0.72),
                tone(freqHz = 587.33, durationMs = 95, gain = gain * 0.55)
            )
            RoboticSoundCue.SYSTEM_BOOT -> concat(
                tone(freqHz = 392.0, durationMs = 90, gain = gain * 0.65),
                silence(22),
                tone(freqHz = 523.25, durationMs = 90, gain = gain * 0.72),
                silence(22),
                tone(freqHz = 783.99, durationMs = 150, gain = gain * 0.78)
            )
            RoboticSoundCue.ELECTRONIC_STARTUP -> concat(
                tone(freqHz = 660.0, durationMs = 48, gain = gain * 0.58),
                silence(24),
                tone(freqHz = 880.0, durationMs = 52, gain = gain * 0.62),
                silence(24),
                tone(freqHz = 1046.5, durationMs = 68, gain = gain * 0.58)
            )
            RoboticSoundCue.AI_CORE_ACTIVATION -> harmonicChord(
                freqsHz = doubleArrayOf(261.63, 392.0, 523.25, 783.99),
                durationMs = 310,
                gain = gain * 0.72
            )
            RoboticSoundCue.SCANNER -> sweep(
                startHz = 440.0,
                endHz = 1280.0,
                durationMs = 185,
                gain = gain * 0.52,
                modHz = 18.0
            )
            RoboticSoundCue.PROCESSING -> concat(
                tone(freqHz = 720.0, durationMs = 42, gain = gain * 0.45),
                silence(58),
                tone(freqHz = 840.0, durationMs = 42, gain = gain * 0.42)
            )
            RoboticSoundCue.LISTENING -> concat(
                tone(freqHz = 587.33, durationMs = 62, gain = gain * 0.56),
                silence(20),
                tone(freqHz = 880.0, durationMs = 88, gain = gain * 0.64)
            )
            RoboticSoundCue.SUCCESS -> concat(
                tone(freqHz = 523.25, durationMs = 65, gain = gain * 0.56),
                silence(18),
                tone(freqHz = 659.25, durationMs = 65, gain = gain * 0.62),
                silence(18),
                tone(freqHz = 987.77, durationMs = 135, gain = gain * 0.68)
            )
            RoboticSoundCue.WARNING -> concat(
                tone(freqHz = 340.0, durationMs = 85, gain = gain * 0.62),
                silence(45),
                tone(freqHz = 290.0, durationMs = 110, gain = gain * 0.62)
            )
            RoboticSoundCue.SHUTDOWN -> concat(
                sweep(startHz = 640.0, endHz = 140.0, durationMs = 260, gain = gain * 0.62)
            )
        }
    }

    private fun tone(freqHz: Double, durationMs: Int, gain: Double): ByteArray {
        val count = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(1)
        val out = ByteArray(count * 2)
        val fade = (count * 0.16).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val env = envelope(i, count, fade)
            val t = i.toDouble() / SAMPLE_RATE
            // Fundamental + gentle 2nd harmonic for sleek metallic-glass robotic texture
            val sample = (sin(2.0 * PI * freqHz * t) * 0.84 +
                sin(2.0 * PI * freqHz * 2.0 * t) * 0.16) * gain * env
            writePcm16(out, i, sample)
        }
        return out
    }

    private fun sweep(
        startHz: Double,
        endHz: Double,
        durationMs: Int,
        gain: Double,
        modHz: Double = 0.0
    ): ByteArray {
        val count = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(1)
        val out = ByteArray(count * 2)
        val fade = (count * 0.18).toInt().coerceAtLeast(1)
        var phase = 0.0
        for (i in 0 until count) {
            val progress = i.toDouble() / count
            val freq = startHz + (endHz - startHz) * progress
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val mod = if (modHz > 0.0) (0.78 + 0.22 * sin(2.0 * PI * modHz * i / SAMPLE_RATE)) else 1.0
            val sample = sin(phase) * gain * envelope(i, count, fade) * mod
            writePcm16(out, i, sample)
        }
        return out
    }

    private fun harmonicChord(freqsHz: DoubleArray, durationMs: Int, gain: Double): ByteArray {
        val count = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(1)
        val out = ByteArray(count * 2)
        val fade = (count * 0.12).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val decay = exp(-3.4 * i.toDouble() / count)
            val env = envelope(i, count, fade) * decay
            var mix = 0.0
            for (f in freqsHz) {
                mix += sin(2.0 * PI * f * t)
            }
            mix /= freqsHz.size.coerceAtLeast(1)
            writePcm16(out, i, mix * gain * env * 1.45)
        }
        return out
    }

    private fun silence(durationMs: Int): ByteArray {
        val count = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(0)
        return ByteArray(count * 2)
    }

    private fun envelope(index: Int, total: Int, fade: Int): Double = when {
        index < fade -> index.toDouble() / fade
        index > total - fade -> (total - index).toDouble() / fade
        else -> 1.0
    }.coerceIn(0.0, 1.0)

    private fun writePcm16(buf: ByteArray, sampleIndex: Int, value: Double) {
        val pcm = (value * 32767.0).toInt().coerceIn(-32768, 32767)
        val idx = sampleIndex * 2
        buf[idx] = (pcm and 0xFF).toByte()
        buf[idx + 1] = ((pcm shr 8) and 0xFF).toByte()
    }

    private fun concat(vararg parts: ByteArray): ByteArray {
        val total = parts.sumOf { it.size }
        val result = ByteArray(total)
        var offset = 0
        for (p in parts) {
            p.copyInto(result, offset)
            offset += p.size
        }
        return result
    }
}
