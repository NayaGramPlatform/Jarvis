package org.nayagram.mirahai.wake

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.google.gson.JsonParser
import org.nayagram.mirahai.data.JarvisConstants
import org.vosk.Model
import org.vosk.Recognizer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offline wake-word listener using Vosk constrained grammar on a custom 16 kHz AudioRecord.
 * Must be stopped synchronously via stopSync() before starting a Gemini Live session.
 */
class WakeWordEngine(private val context: Context) {

    private val running = AtomicBoolean(false)
    private val lock = Any()

    private var recordThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var recognizer: Recognizer? = null

    fun start(onWakeDetected: () -> Unit, onError: (String) -> Unit): Boolean {
        synchronized(lock) {
            if (running.get()) return true

            val model: Model = try {
                VoskModelLoader.loadOrGet(context)
            } catch (_: Throwable) {
                onError("wake model failed")
                return false
            }

            val primaryGrammar = """["hey mirah","ok mirah","mirah","hey mira","ok mira","mira","[unk]"]"""
            val rec = try {
                Recognizer(model, SAMPLE_RATE.toFloat(), primaryGrammar)
            } catch (_: Throwable) {
                try {
                    Recognizer(model, SAMPLE_RATE.toFloat(), """["hey mira","ok mira","mira","[unk]"]""")
                } catch (_: Throwable) {
                    onError("wake init failed")
                    return false
                }
            }

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                runCatching { rec.close() }
                onError("mic unavailable")
                return false
            }
            val bufferSize = maxOf(minBuf, READ_BYTES * 4)

            val record = openAndStartRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, bufferSize)
                ?: openAndStartRecord(MediaRecorder.AudioSource.MIC, bufferSize)

            if (record == null) {
                runCatching { rec.close() }
                onError("wake mic failed")
                return false
            }

            recognizer = rec
            audioRecord = record
            running.set(true)

            val thread = Thread({
                val buffer = ByteArray(READ_BYTES)
                try {
                    while (running.get()) {
                        val read = record.read(buffer, 0, buffer.size)
                        if (read <= 0) {
                            if (running.get()) Thread.sleep(10)
                            continue
                        }
                        // Ignore partialResult completely; only fire on finalized exact matches.
                        if (rec.acceptWaveForm(buffer, read)) {
                            val text = extractText(rec.result)
                            if ((text in JarvisConstants.WAKE_PHRASES || text in PHONETIC_MIRAH_ALIASES) &&
                                running.compareAndSet(true, false)
                            ) {
                                // Release the wake-word recorder and recognizer on this worker
                                // before notifying the controller to open the live microphone.
                                stopSync()
                                onWakeDetected()
                                break
                            }
                        }
                    }
                } catch (_: Throwable) {
                    val shouldReport = running.getAndSet(false)
                    stopSync()
                    if (shouldReport) onError("wake mic failed")
                }
            }, "MirahWakeWord")
            recordThread = thread
            thread.start()
            return true
        }
    }

    /**
     * Synchronously stops and releases AudioRecord and closes Recognizer before returning.
     */
    fun stopSync() {
        val threadToJoin: Thread?
        synchronized(lock) {
            running.set(false)
            runCatching { audioRecord?.stop() }
            threadToJoin = recordThread
            recordThread = null
        }

        if (threadToJoin != null && threadToJoin != Thread.currentThread()) {
            // AudioRecord.stop() unblocks the blocking read. Do not release the
            // recognizer while the worker may still be using it.
            var interrupted = false
            while (threadToJoin.isAlive) {
                try {
                    threadToJoin.join()
                } catch (_: InterruptedException) {
                    interrupted = true
                }
            }
            if (interrupted) Thread.currentThread().interrupt()
        }

        synchronized(lock) {
            runCatching { audioRecord?.release() }
            audioRecord = null
            runCatching { recognizer?.close() }
            recognizer = null
        }
    }

    fun isRunning(): Boolean = running.get()

    @SuppressLint("MissingPermission")
    private fun openAndStartRecord(source: Int, bufferSize: Int): AudioRecord? {
        val candidate = runCatching {
            AudioRecord(
                source,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        }.getOrNull() ?: return null

        if (candidate.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { candidate.release() }
            return null
        }

        val started = runCatching {
            candidate.startRecording()
            candidate.recordingState == AudioRecord.RECORDSTATE_RECORDING
        }.getOrDefault(false)

        if (!started) {
            runCatching { candidate.stop() }
            runCatching { candidate.release() }
            return null
        }
        return candidate
    }

    private fun extractText(jsonResult: String?): String {
        if (jsonResult.isNullOrBlank()) return ""
        return runCatching {
            JsonParser.parseString(jsonResult).asJsonObject
                .get("text")?.asString?.trim()?.lowercase().orEmpty()
        }.getOrDefault("")
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val READ_BYTES = 3200 // 100 ms @ 16 kHz mono 16-bit
        private val PHONETIC_MIRAH_ALIASES = setOf("hey mira", "ok mira", "mira")
    }
}
