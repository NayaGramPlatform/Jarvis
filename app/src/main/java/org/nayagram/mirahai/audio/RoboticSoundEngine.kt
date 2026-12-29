package org.nayagram.mirahai.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import org.nayagram.mirahai.data.JarvisPreferences

/**
 * Lifecycle-aware, non-overlapping robotic SFX player.
 * - Uses AudioFocus (transient-may-duck) without hijacking voice calls or Bluetooth mic routing.
 * - Automatically skips UI tones during active Live Voice speech/mic capture.
 * - Deduplicates rapid identical cues and releases AudioTrack cleanly after each playback.
 */
class RoboticSoundEngine(
    context: Context,
    private val prefs: JarvisPreferences
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "MirahRoboticSfx").apply { isDaemon = true }
    }
    private val lastPlayedMs = ConcurrentHashMap<RoboticSoundCue, Long>()
    private val released = AtomicBoolean(false)

    @Volatile
    private var liveVoiceBusy: Boolean = false

    @Volatile
    private var activeTrack: AudioTrack? = null

    fun setLiveVoiceBusy(busy: Boolean) {
        liveVoiceBusy = busy
    }

    fun play(cue: RoboticSoundCue, ignoreLiveVoiceGuard: Boolean = false, preview: Boolean = false) {
        if (released.get()) return
        if (!preview) {
            if (!prefs.isSfxEnabled() || prefs.isSfxMuted()) return
            when (cue.category) {
                SoundCategory.STARTUP -> if (!prefs.isBootSoundEnabled()) return
                SoundCategory.BUTTON -> if (!prefs.isButtonSoundsEnabled()) return
                SoundCategory.NOTIFICATION -> if (!prefs.isNotificationSoundsEnabled()) return
                SoundCategory.VOICE -> if (!prefs.isVoiceSoundsEnabled()) return
            }
            if (!ignoreLiveVoiceGuard && liveVoiceBusy && cue != RoboticSoundCue.LISTENING && cue != RoboticSoundCue.SHUTDOWN) {
                return
            }
        }
        val volume = prefs.getCategoryVolume(cue.category).let { if (preview && it < 0.08f) 0.35f else it }
        if (volume <= 0.01f) return

        val now = System.currentTimeMillis()
        val prev = lastPlayedMs[cue] ?: 0L
        if (!preview && now - prev < cue.minIntervalMs) return
        lastPlayedMs[cue] = now

        runCatching {
            executor.execute {
                playBlocking(cue, volume)
            }
        }
    }

    private fun playBlocking(cue: RoboticSoundCue, volume: Float) {
        if (released.get()) return
        val pcm = RoboticSoundSynthesizer.synthesize(cue, volume)
        if (pcm.isEmpty()) return

        // Respect phone call / ringer-silent modes except during explicit Settings preview
        val mode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_RINGTONE) return

        val attrs = AudioAttributes.Builder()
            .setUsage(
                if (liveVoiceBusy) AudioAttributes.USAGE_VOICE_COMMUNICATION
                else AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
            )
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // Avoid competing audio focus while Gemini Live holds communication focus.
        val focusReq = if (!liveVoiceBusy && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .build()
        } else null
        val focusGranted = if (focusReq != null) {
            runCatching {
                audioManager?.requestAudioFocus(focusReq) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }.getOrDefault(true)
        } else true
        if (!focusGranted) return

        stopActiveTrack()
        val format = AudioFormat.Builder()
            .setSampleRate(RoboticSoundSynthesizer.SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(pcm.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull()

        try {
            if (track != null) {
                activeTrack = track
                track.write(pcm, 0, pcm.size)
                track.play()
                val durationMs = ((pcm.size / 2) * 1000L) / RoboticSoundSynthesizer.SAMPLE_RATE + 40L
                Thread.sleep(durationMs.coerceIn(80L, 900L))
            }
        } catch (_: Throwable) {
            // Best-effort non-fatal UI audio cue
        } finally {
            runCatching {
                track?.stop()
                track?.release()
            }
            if (activeTrack === track) activeTrack = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusReq != null) {
                runCatching { audioManager?.abandonAudioFocusRequest(focusReq) }
            }
        }
    }

    fun stopActiveTrack() {
        val current = activeTrack ?: return
        activeTrack = null
        runCatching {
            current.pause()
            current.flush()
            current.stop()
            current.release()
        }
    }

    fun release() {
        if (released.compareAndSet(false, true)) {
            stopActiveTrack()
            runCatching { executor.shutdownNow() }
        }
    }
}
