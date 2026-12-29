package org.nayagram.mirahai.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sqrt

/**
 * Streams 24 kHz mono 16-bit PCM audio on an urgent-audio thread with instant barge-in flush.
 */
class PcmPlayer(
    private val onLevel: (Float) -> Unit,
    private val onPlaybackStateChanged: (Boolean) -> Unit,
    private val speechRateProvider: () -> Float = { SpeechSpeedPolicy.DEFAULT_RATE }
) {

    private data class AudioChunk(val generation: Int, val pcm: ByteArray)

    private val generation = AtomicInteger(0)
    // Makes generation capture + queue insertion atomic against interrupt/stop clearing.
    private val enqueueLock = Any()
    // Distinguishes worker lifetimes so a quick restart cannot revive an old worker.
    private val workerEpoch = AtomicInteger(0)
    private val queue = BoundedAudioQueue<AudioChunk>(MAX_QUEUED_AUDIO_BYTES) { it.pcm.size }
    private val running = AtomicBoolean(false)
    private val activelyWriting = AtomicBoolean(false)
    private val lastAudioEndMs = AtomicLong(0L)

    private var track: AudioTrack? = null
    private var playThread: Thread? = null

    @Synchronized
    fun start() {
        if (running.get()) return
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(SAMPLE_RATE / 5)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minBuf * 3, SAMPLE_RATE))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_NONE)
            .build()

        applyPlaybackSpeed(audioTrack, speechRateProvider())
        audioTrack.play()
        track = audioTrack
        val epoch = workerEpoch.incrementAndGet()
        running.set(true)

        val thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            while (running.get() && workerEpoch.get() == epoch) {
                val chunk = queue.poll(POLL_INTERVAL_MS)
                if (chunk == null) {
                    if (activelyWriting.getAndSet(false)) {
                        lastAudioEndMs.set(System.currentTimeMillis())
                        onLevel(0f)
                        onPlaybackStateChanged(false)
                    }
                    continue
                }
                if (chunk.generation != generation.get()) {
                    continue
                }
                val isTurnStart = !activelyWriting.getAndSet(true)
                if (isTurnStart) {
                    applyFadeIn(chunk.pcm)
                    onPlaybackStateChanged(true)
                }
                onLevel(computeRmsLevel(chunk.pcm))
                writeChunk(audioTrack, chunk, epoch)
            }
            // A stale worker must not overwrite the state of a newer playback session.
            if (workerEpoch.get() == epoch) {
                onLevel(0f)
                onPlaybackStateChanged(false)
            }
        }, "JarvisPcmPlayer")
        playThread = thread
        thread.start()
    }

    fun enqueue(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        // Keep the generation check and insertion atomic against interrupt/stop.
        synchronized(enqueueLock) {
            if (!running.get()) return
            // The worker consumes this asynchronously, so isolate it from caller-side mutation.
            queue.offer(AudioChunk(generation.get(), pcmBytes.copyOf()))
        }
    }

    /**
     * Immediately interrupts playback on barge-in: increments generation, drains queue,
     * and calls pause() + flush() + play().
     */
    @Synchronized
    fun interrupt() {
        synchronized(enqueueLock) {
            generation.incrementAndGet()
            queue.clear()
        }
        val t = track
        if (t != null && t.state == AudioTrack.STATE_INITIALIZED) {
            runCatching {
                t.pause()
                t.flush()
                applyPlaybackSpeed(t, speechRateProvider())
                t.play()
            }
        }
        activelyWriting.set(false)
        lastAudioEndMs.set(System.currentTimeMillis())
        onLevel(0f)
        onPlaybackStateChanged(false)
    }

    fun isPlaying(): Boolean = activelyWriting.get() || !queue.isEmpty()

    fun msSinceLastPlaybackEnd(): Long {
        if (isPlaying()) return 0L
        val endMs = lastAudioEndMs.get()
        return if (endMs <= 0L) Long.MAX_VALUE else (System.currentTimeMillis() - endMs).coerceAtLeast(0L)
    }

    fun awaitDrain(timeoutMs: Long = 8_000L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline && running.get()) {
            if (!isPlaying()) return true
            Thread.sleep(40)
        }
        return !isPlaying()
    }

    @Synchronized
    fun stop() {
        running.set(false)
        workerEpoch.incrementAndGet()
        synchronized(enqueueLock) {
            generation.incrementAndGet()
            queue.clear()
        }

        // Detach the track immediately, but never release it while the audio
        // worker may still be inside AudioTrack.write(). pause()/flush() asks
        // the platform to unblock a pending write; cleanup then waits for the
        // worker to exit before releasing the native audio resource.
        val worker = playThread
        playThread = null
        val audioTrack = track
        track = null

        if (audioTrack != null) {
            runCatching {
                if (audioTrack.state == AudioTrack.STATE_INITIALIZED) {
                    audioTrack.pause()
                    audioTrack.flush()
                }
            }

            if (worker == null || !worker.isAlive) {
                releaseTrack(audioTrack)
            } else {
                Thread({
                    var interrupted = false
                    while (worker.isAlive) {
                        try {
                            worker.join()
                        } catch (_: InterruptedException) {
                            interrupted = true
                        }
                    }
                    releaseTrack(audioTrack)
                    if (interrupted) Thread.currentThread().interrupt()
                }, "MirahPcmCleanup").apply {
                    isDaemon = true
                    start()
                }
            }
        }

        activelyWriting.set(false)
        onLevel(0f)
        onPlaybackStateChanged(false)
    }

    /**
     * Updates active track playback speed cleanly while keeping voice pitch natural (1.0x).
     * Gracefully no-ops if the platform audio HAL rejects PlaybackParams.
     */
    fun applySpeechRate(rate: Float) {
        val t = track ?: return
        if (t.state == AudioTrack.STATE_INITIALIZED) {
            applyPlaybackSpeed(t, rate)
        }
    }

    private fun applyPlaybackSpeed(audioTrack: AudioTrack, requestedRate: Float) {
        val clamped = SpeechSpeedPolicy.clamp(requestedRate)
        runCatching {
            val params = PlaybackParams()
                .setSpeed(clamped)
                .setPitch(SpeechSpeedPolicy.NEUTRAL_PITCH)
            audioTrack.playbackParams = params
        }
    }

    private fun releaseTrack(audioTrack: AudioTrack) {
        runCatching {
            if (audioTrack.state == AudioTrack.STATE_INITIALIZED) {
                audioTrack.stop()
            }
        }
        runCatching { audioTrack.release() }
    }

    private fun writeChunk(audioTrack: AudioTrack, chunk: AudioChunk, epoch: Int) {
        var offset = 0
        val data = chunk.pcm
        while (offset < data.size && running.get() &&
            workerEpoch.get() == epoch && chunk.generation == generation.get()
        ) {
            val written = audioTrack.write(data, offset, data.size - offset, AudioTrack.WRITE_BLOCKING)
            if (written <= 0) break
            offset += written
        }
    }

    private fun applyFadeIn(pcm: ByteArray) {
        val totalSamples = pcm.size / 2
        val fadeSamples = minOf(totalSamples, SAMPLE_RATE / 100) // ~10 ms warm click-free start
        if (fadeSamples <= 1) return
        for (i in 0 until fadeSamples) {
            val factor = i.toFloat() / fadeSamples.toFloat()
            val lo = pcm[i * 2].toInt() and 0xFF
            val hi = pcm[i * 2 + 1].toInt()
            val sample = (hi shl 8) or lo
            val scaled = (sample * factor).toInt().coerceIn(-32768, 32767)
            pcm[i * 2] = (scaled and 0xFF).toByte()
            pcm[i * 2 + 1] = ((scaled shr 8) and 0xFF).toByte()
        }
    }

    private fun computeRmsLevel(pcm: ByteArray): Float {
        val samples = pcm.size / 2
        if (samples <= 0) return 0f
        var sumSq = 0.0
        var i = 0
        while (i + 1 < pcm.size) {
            val lo = pcm[i].toInt() and 0xFF
            val hi = pcm[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val norm = sample / 32768.0
            sumSq += norm * norm
            i += 2
        }
        val rms = sqrt(sumSq / samples).toFloat()
        return (rms * 3.6f).coerceIn(0f, 1f)
    }

    companion object {
        const val SAMPLE_RATE = 24_000
        // About 30 seconds of 24 kHz mono 16-bit PCM so long stories never drop audio chunks.
        private const val MAX_QUEUED_AUDIO_BYTES = SAMPLE_RATE * 2 * 30
        private const val POLL_INTERVAL_MS = 50L
    }
}
