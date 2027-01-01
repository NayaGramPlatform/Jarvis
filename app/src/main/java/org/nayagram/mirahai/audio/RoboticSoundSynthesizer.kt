package org.nayagram.mirahai.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class SoundCategory(val label: String) {
    STARTUP("Startup & Boot"),
    BUTTON("Buttons & Navigation"),
    NOTIFICATION("Notifications & Status"),
    VOICE("Voice Assistant")
}

/** Original synthesized robotic sound cues grouped by category. */
enum class RoboticSoundCue(
    val id: String,
    val label: String,
    val minIntervalMs: Long,
    val category: SoundCategory,
    val isStartupCue: Boolean = false
) {
    // Startup & Boot
    POWER_ON("power_on", "Power On", 600L, SoundCategory.STARTUP, isStartupCue = true),
    SYSTEM_BOOT("system_boot", "System Boot", 700L, SoundCategory.STARTUP, isStartupCue = true),
    ELECTRONIC_STARTUP("electronic_startup", "Startup Hum", 600L, SoundCategory.STARTUP, isStartupCue = true),
    AI_CORE_ACTIVATION("ai_core", "AI Core Ready", 650L, SoundCategory.STARTUP, isStartupCue = true),
    SCANNER("scanner", "Scanner", 400L, SoundCategory.STARTUP, isStartupCue = true),

    // Buttons & Navigation
    BUTTON_CLICK("button_click", "Button Tap", 90L, SoundCategory.BUTTON),
    AIR_MOUSE_CLICK("air_mouse_click", "AirMouse Sparkle", 75L, SoundCategory.BUTTON),
    PRIMARY_CONFIRM("primary_confirm", "Confirm", 160L, SoundCategory.BUTTON),
    NAV_TRANSITION("nav_transition", "Navigation", 180L, SoundCategory.BUTTON),
    TOGGLE_ON("toggle_on", "Toggle", 140L, SoundCategory.BUTTON),

    // Notifications
    NOTIFY_INCOMING("notify_incoming", "Notification", 450L, SoundCategory.NOTIFICATION),
    SUCCESS("success", "Action Done", 350L, SoundCategory.NOTIFICATION),
    WARNING("warning", "Warning", 500L, SoundCategory.NOTIFICATION),
    ERROR_ALERT("error_alert", "Error", 500L, SoundCategory.NOTIFICATION),
    RECOVERY_DONE("recovery_done", "Recovery Done", 450L, SoundCategory.NOTIFICATION),
    ACTION_EXECUTE("action_execute", "Action Execute", 320L, SoundCategory.NOTIFICATION),

    // Voice Assistant
    PROCESSING("processing", "Processing", 600L, SoundCategory.VOICE),
    LISTENING("listening", "Listening", 350L, SoundCategory.VOICE),
    SPEAKING_START("speaking_start", "Speaking", 350L, SoundCategory.VOICE),
    SHUTDOWN("shutdown", "Shutdown", 450L, SoundCategory.VOICE)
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
            RoboticSoundCue.BUTTON_CLICK -> tone(freqHz = 960.0, durationMs = 28, gain = gain * 0.38)
            RoboticSoundCue.AIR_MOUSE_CLICK -> concat(
                sweep(startHz = 1480.0, endHz = 2420.0, durationMs = 24, gain = gain * 0.62),
                harmonicChord(
                    freqsHz = doubleArrayOf(1318.51, 1975.53, 2637.02),
                    durationMs = 110,
                    gain = gain * 0.44
                )
            )
            RoboticSoundCue.PRIMARY_CONFIRM -> concat(
                tone(freqHz = 659.25, durationMs = 44, gain = gain * 0.52),
                silence(14),
                tone(freqHz = 987.77, durationMs = 66, gain = gain * 0.58)
            )
            RoboticSoundCue.NAV_TRANSITION -> sweep(startHz = 420.0, endHz = 720.0, durationMs = 68, gain = gain * 0.40)
            RoboticSoundCue.TOGGLE_ON -> sweep(startHz = 560.0, endHz = 1040.0, durationMs = 52, gain = gain * 0.45)
            RoboticSoundCue.NOTIFY_INCOMING -> concat(
                tone(freqHz = 783.99, durationMs = 58, gain = gain * 0.55),
                silence(22),
                tone(freqHz = 1046.5, durationMs = 95, gain = gain * 0.62)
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
            RoboticSoundCue.SPEAKING_START -> sweep(startHz = 480.0, endHz = 760.0, durationMs = 75, gain = gain * 0.48)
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
            RoboticSoundCue.ERROR_ALERT -> concat(
                tone(freqHz = 280.0, durationMs = 95, gain = gain * 0.66),
                silence(36),
                tone(freqHz = 210.0, durationMs = 135, gain = gain * 0.68)
            )
            RoboticSoundCue.ACTION_EXECUTE -> concat(
                tone(freqHz = 620.0, durationMs = 46, gain = gain * 0.48),
                silence(16),
                tone(freqHz = 930.0, durationMs = 58, gain = gain * 0.54)
            )
            RoboticSoundCue.RECOVERY_DONE -> concat(
                tone(freqHz = 440.0, durationMs = 58, gain = gain * 0.48),
                silence(18),
                tone(freqHz = 554.37, durationMs = 58, gain = gain * 0.54),
                silence(18),
                tone(freqHz = 659.25, durationMs = 120, gain = gain * 0.60)
            )
            RoboticSoundCue.SHUTDOWN -> concat(
                sweep(startHz = 620.0, endHz = 180.0, durationMs = 210, gain = gain * 0.60),
                silence(25),
                tone(freqHz = 140.0, durationMs = 90, gain = gain * 0.35)
            )
        }
    }

    private fun tone(freqHz: Double, durationMs: Int, gain: Double): ByteArray {
        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val out = ByteArray(sampleCount * 2)
        val fadeSamples = (SAMPLE_RATE * 0.008).toInt().coerceAtLeast(1)
        for (i in 0 until sampleCount) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = envelope(i, sampleCount, fadeSamples)
            val s = (sin(2.0 * PI * freqHz * t) + 0.14 * sin(4.0 * PI * freqHz * t)) * gain * env
            writePcm16(out, i, s)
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
        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val out = ByteArray(sampleCount * 2)
        val fadeSamples = (SAMPLE_RATE * 0.010).toInt().coerceAtLeast(1)
        var phase = 0.0
        for (i in 0 until sampleCount) {
            val frac = i.toDouble() / sampleCount.coerceAtLeast(1)
            val freq = startHz + (endHz - startHz) * frac
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val mod = if (modHz > 0.0) 0.72 + 0.28 * sin(2.0 * PI * modHz * i / SAMPLE_RATE) else 1.0
            val env = envelope(i, sampleCount, fadeSamples)
            writePcm16(out, i, sin(phase) * gain * env * mod)
        }
        return out
    }

    private fun harmonicChord(freqsHz: DoubleArray, durationMs: Int, gain: Double): ByteArray {
        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val out = ByteArray(sampleCount * 2)
        val fadeSamples = (SAMPLE_RATE * 0.016).toInt().coerceAtLeast(1)
        for (i in 0 until sampleCount) {
            val t = i.toDouble() / SAMPLE_RATE
            val decay = exp(-3.0 * i.toDouble() / sampleCount.coerceAtLeast(1))
            val env = envelope(i, sampleCount, fadeSamples) * (0.45 + 0.55 * decay)
            var sum = 0.0
            for (f in freqsHz) sum += sin(2.0 * PI * f * t)
            writePcm16(out, i, (sum / freqsHz.size) * gain * env)
        }
        return out
    }

    private fun silence(durationMs: Int): ByteArray = ByteArray(((SAMPLE_RATE * durationMs) / 1000) * 2)

    private fun envelope(index: Int, total: Int, fade: Int): Double {
        val attack = if (index < fade) index.toDouble() / fade else 1.0
        val release = if (index > total - fade) ((total - index).coerceAtLeast(0)).toDouble() / fade else 1.0
        return (attack * release).coerceIn(0.0, 1.0)
    }

    private fun writePcm16(out: ByteArray, index: Int, sample: Double) {
        val clamped = (sample.coerceIn(-1.0, 1.0) * 32767.0).toInt()
        out[index * 2] = (clamped and 0xFF).toByte()
        out[index * 2 + 1] = ((clamped shr 8) and 0xFF).toByte()
    }

    private fun concat(vararg chunks: ByteArray): ByteArray {
        val total = chunks.sumOf { it.size }
        val result = ByteArray(total)
        var pos = 0
        for (chunk in chunks) {
            chunk.copyInto(result, destinationOffset = pos)
            pos += chunk.size
        }
        return result
    }
}
