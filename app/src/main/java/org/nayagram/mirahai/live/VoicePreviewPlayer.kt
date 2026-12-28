package org.nayagram.mirahai.live

import android.content.Context
import org.nayagram.mirahai.audio.AudioSessionRouter
import org.nayagram.mirahai.data.JarvisConstants
import org.nayagram.mirahai.audio.PcmPlayer
import org.nayagram.mirahai.data.JarvisPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * Previews a chosen voice by opening a short Gemini Live session and streaming a single sample line.
 */
class VoicePreviewPlayer(
    private val context: Context,
    private val prefs: JarvisPreferences
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val generation = AtomicLong(0L)

    @Volatile private var currentClient: GeminiLiveClient? = null
    @Volatile private var currentPlayer: PcmPlayer? = null
    @Volatile private var currentRouter: AudioSessionRouter? = null
    @Volatile private var timeoutJob: Job? = null

    @Synchronized
    fun playPreview(
        voiceName: String,
        onState: (playingVoice: String?) -> Unit,
        onError: (String) -> Unit
    ) {
        stop()
        val previewGeneration = generation.incrementAndGet()
        val resolvedVoice = JarvisConstants.resolveVoiceName(voiceName)
        if (resolvedVoice == null) {
            onError("choose one of the available voices")
            onState(null)
            return
        }
        prefs.setVoice(resolvedVoice)

        val apiKey = prefs.getApiKey()
        if (apiKey.isNullOrBlank()) {
            onError("add your api key in settings")
            onState(null)
            return
        }

        onState(resolvedVoice)
        val router = AudioSessionRouter(context).also { it.acquire() }
        val player = PcmPlayer(onLevel = {}, onPlaybackStateChanged = {}).also { it.start() }
        val client = GeminiLiveClient()

        currentRouter = router
        currentPlayer = player
        currentClient = client

        timeoutJob = scope.launch {
            delay(12_000L)
            if (generation.get() == previewGeneration && currentClient === client) {
                stop()
                onState(null)
            }
        }

        client.connect(
            apiKey = apiKey,
            voiceName = resolvedVoice,
            systemInstruction = "You are Jarvis. Speak concisely and naturally.",
            includeTools = false,
            listener = object : GeminiLiveClient.Listener {
                override fun onSetupComplete() {
                    if (!isCurrent(previewGeneration, client)) return
                    client.sendClientUserText("Say only: Hi, this is my new voice.")
                }

                override fun onAudioChunk(pcmBytes: ByteArray) {
                    if (!isCurrent(previewGeneration, client)) return
                    player.enqueue(pcmBytes)
                }

                override fun onInterrupted() {
                    if (!isCurrent(previewGeneration, client)) return
                    player.interrupt()
                }

                override fun onTurnComplete() {
                    if (!isCurrent(previewGeneration, client)) return
                    scope.launch {
                        // Do not leave queued audio playing after the preview session closes.
                        // A timeout is treated as an incomplete preview and explicitly flushed.
                        val drained = player.awaitDrain(6_000L)
                        if (isCurrent(previewGeneration, client)) {
                            if (!drained) player.interrupt()
                            stop()
                            onState(null)
                        }
                    }
                }

                override fun onInputTranscription(text: String) {}
                override fun onToolCalls(calls: List<GeminiLiveClient.FunctionCallItem>) {}
                override fun onGoAway() {}

                override fun onClosed(code: Int, reason: String) {
                    if (!isCurrent(previewGeneration, client)) return
                    stop()
                    onState(null)
                }

                override fun onFailure(errorSummary: String, isTransient: Boolean) {
                    if (!isCurrent(previewGeneration, client)) return
                    stop()
                    onError(errorSummary)
                    onState(null)
                }
            }
        )
    }

    private fun isCurrent(id: Long, client: GeminiLiveClient): Boolean {
        return generation.get() == id && currentClient === client
    }

    @Synchronized
    fun stop() {
        generation.incrementAndGet()
        timeoutJob?.cancel()
        timeoutJob = null

        // Detach resources before closing: late callbacks from the previous preview
        // must never stop or update a newer preview session.
        val oldClient = currentClient
        val oldPlayer = currentPlayer
        val oldRouter = currentRouter
        currentClient = null
        currentPlayer = null
        currentRouter = null

        runCatching { oldClient?.close(1000, "preview_done") }
        runCatching { oldPlayer?.stop() }
        runCatching { oldRouter?.release() }
    }
}
