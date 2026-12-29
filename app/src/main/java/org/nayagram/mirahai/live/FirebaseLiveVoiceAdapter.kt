package org.nayagram.mirahai.live

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveServerSetupComplete
import com.google.firebase.ai.type.LiveServerToolCall
import com.google.firebase.ai.type.LiveServerToolCallCancellation
import com.google.firebase.ai.type.LiveServerUnknownMessage
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.nayagram.mirahai.data.JarvisConstants
import org.nayagram.mirahai.firebase.MirahFirebase
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Isolated adapter bridging Firebase AI Logic Live API (`gemini-4-live`)
 * to Mirah AI's existing `GeminiLiveClient.Listener` contract.
 *
 * SAFETY & OWNERSHIP GUARANTEES:
 * - Never embeds or requests a raw Gemini API key.
 * - Initializes Firebase App Check (`MirahFirebase.initialize`) before creating the model.
 * - Does NOT call `LiveSession.startAudioConversation()`, keeping `MicRecorder` (16 kHz)
 *   and `PcmPlayer` (24 kHz) as the sole audio owners.
 * - Binds every tool call and response to `LiveSessionGenerationGuard` so stale
 *   responses cannot cross session boundaries after reconnect or close.
 * - Emits `FunctionCallItem` only; execution stays gated by `ToolDispatcher`,
 *   `ToolDispatchGuard`, and `OneShotApprovalGate`.
 * - Legacy `GeminiLiveClient` remains the default production fallback.
 */
@OptIn(PublicPreviewAPI::class)
class FirebaseLiveVoiceAdapter(
    private val context: Context,
    private val scope: CoroutineScope,
    private val modelName: String = LiveTransportConfig.FIREBASE_LIVE_MODEL,
    private val toolsProvider: () -> List<Tool> = FirebaseLiveToolSchemas::buildTools
) {
    private val sendMutex = Mutex()
    // Keep at most 100 ms of waiting microphone audio; discard stale frames under backpressure.
    private val audioSendQueue = Channel<AudioSendRequest>(
        capacity = MAX_PENDING_AUDIO_FRAMES - 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val guard = LiveSessionGenerationGuard()
    private val sessionStateLock = Any()

    private data class SessionSnapshot(
        val session: LiveSession,
        val generation: Long,
        val listener: GeminiLiveClient.Listener
    )

    private data class AudioSendRequest(
        val snapshot: SessionSnapshot,
        val pcmBytes: ByteArray
    )

    init {
        // A single sender preserves frame order without creating one coroutine per mic frame.
        scope.launch {
            for (request in audioSendQueue) {
                val snapshot = request.snapshot
                try {
                    sendMutex.withLock {
                        if (!isCurrent(snapshot)) return@withLock
                        snapshot.session.sendAudioRealtime(
                            InlineData(
                                data = request.pcmBytes,
                                mimeType = LiveTransportConfig.INPUT_AUDIO_MIME_TYPE
                            )
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    if (isCurrent(snapshot)) {
                        snapshot.listener.onFailure(
                            formatError(t, "audio send failed"),
                            isTransientError(t)
                        )
                    }
                }
            }
        }
    }

    @Volatile private var activeSession: LiveSession? = null
    @Volatile private var activeGeneration: Long = -1L
    @Volatile private var receiveJob: Job? = null
    @Volatile private var listenerRef: GeminiLiveClient.Listener? = null

    private fun sessionSnapshot(): SessionSnapshot? = synchronized(sessionStateLock) {
        val session = activeSession ?: return@synchronized null
        val generation = activeGeneration
        val listener = listenerRef ?: return@synchronized null
        if (guard.isCurrent(generation)) SessionSnapshot(session, generation, listener) else null
    }

    private fun isCurrent(snapshot: SessionSnapshot): Boolean = synchronized(sessionStateLock) {
        activeSession === snapshot.session &&
            activeGeneration == snapshot.generation &&
            guard.isCurrent(snapshot.generation)
    }

    /**
     * Connects a new Firebase Live session and returns its unique generation token,
     * or -1L if validation/initialization failed synchronously.
     */
    fun connect(
        voiceName: String,
        systemInstruction: String,
        languageCode: String? = null,
        includeTools: Boolean,
        listener: GeminiLiveClient.Listener
    ): Long {
        val resolvedVoice = JarvisConstants.resolveVoiceName(voiceName)
            ?: run {
                listener.onFailure("unsupported voice", isTransient = false)
                return -1L
            }

        if (!MirahFirebase.initialize(context.applicationContext)) {
            listener.onFailure("firebase not configured", isTransient = false)
            return -1L
        }

        close()
        val generation = synchronized(sessionStateLock) {
            guard.beginSession().also {
                activeGeneration = it
                listenerRef = listener
            }
        }
        val setupNotified = AtomicBoolean(false)

        scope.launch {
            try {
                val liveModel = createLiveModel(
                    voiceName = resolvedVoice,
                    systemInstruction = systemInstruction,
                    languageCode = languageCode,
                    includeTools = includeTools
                )

                val session = liveModel.connect()
                val accepted = synchronized(sessionStateLock) {
                    if (activeGeneration == generation && guard.isCurrent(generation)) {
                        activeSession = session
                        true
                    } else {
                        false
                    }
                }
                if (!accepted) {
                    runCatching { session.close() }
                    return@launch
                }
                if (setupNotified.compareAndSet(false, true)) {
                    listener.onSetupComplete()
                }

                val collector = scope.launch(start = CoroutineStart.LAZY) {
                    collectResponses(session, generation, setupNotified, listener)
                }
                val collectorAccepted = synchronized(sessionStateLock) {
                    if (activeSession === session &&
                        activeGeneration == generation &&
                        guard.isCurrent(generation)
                    ) {
                        receiveJob = collector
                        true
                    } else {
                        false
                    }
                }
                if (collectorAccepted) {
                    collector.start()
                } else {
                    collector.cancel()
                    runCatching { session.stopReceiving() }
                    runCatching { session.close() }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (guard.isCurrent(generation)) {
                    listener.onFailure(formatError(t, "firebase live failed"), isTransientError(t))
                }
            }
        }

        return generation
    }

    private fun createLiveModel(
        voiceName: String,
        systemInstruction: String,
        languageCode: String?,
        includeTools: Boolean
    ): LiveGenerativeModel {
        val generationConfig = liveGenerationConfig {
            responseModality = ResponseModality.AUDIO
            speechConfig = if (!languageCode.isNullOrBlank()) {
                SpeechConfig(voice = Voice(voiceName), languageCode = languageCode)
            } else {
                SpeechConfig(voice = Voice(voiceName))
            }
        }

        val systemContent: Content? = systemInstruction
            .trim()
            .takeIf { it.isNotEmpty() }
            ?.let { prompt -> content(role = "system") { text(prompt) } }

        val tools: List<Tool>? = if (includeTools) {
            toolsProvider().takeIf { it.isNotEmpty() }
        } else {
            null
        }

        return Firebase.ai(
            backend = GenerativeBackend.googleAI()
        ).liveModel(
            modelName = modelName,
            generationConfig = generationConfig,
            tools = tools,
            systemInstruction = systemContent
        )
    }

    private suspend fun collectResponses(
        session: LiveSession,
        generation: Long,
        setupNotified: AtomicBoolean,
        listener: GeminiLiveClient.Listener
    ) {
        try {
            session.receive().collect { message ->
                if (!guard.isCurrent(generation)) return@collect

                when (message) {
                    is LiveServerSetupComplete -> {
                        if (setupNotified.compareAndSet(false, true)) {
                            listener.onSetupComplete()
                        }
                    }

                    is LiveServerContent -> {
                        if (message.interrupted) {
                            listener.onInterrupted()
                        }
                        message.content?.parts?.forEach { part ->
                            if (part is InlineDataPart &&
                                part.mimeType.startsWith("audio/pcm", ignoreCase = true)
                            ) {
                                listener.onAudioChunk(part.inlineData)
                            }
                        }
                        if (message.turnComplete) {
                            listener.onTurnComplete()
                        }
                    }

                    is LiveServerToolCall -> {
                        val calls = message.functionCalls.mapNotNull(::toFunctionCallItem)
                        if (calls.isNotEmpty()) {
                            listener.onToolCalls(calls)
                        }
                    }

                    is LiveServerToolCallCancellation -> {
                        // Fail-closed: never auto-approve or replay cancelled tool calls.
                    }

                    is LiveServerGoAway -> listener.onGoAway()

                    is LiveServerUnknownMessage -> {
                        // Safely ignore unknown future server frames.
                    }
                }
            }

            if (guard.isCurrent(generation)) {
                listener.onClosed(1000, "stream_ended")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (guard.isCurrent(generation)) {
                listener.onFailure(formatError(t, "stream failed"), isTransientError(t))
            }
        }
    }

    fun sendAudioChunk(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        val snapshot = sessionSnapshot() ?: return
        // Copy ownership at the boundary; MicRecorder may reuse its source buffer.
        audioSendQueue.trySend(AudioSendRequest(snapshot, pcmBytes.copyOf()))
    }

    fun sendClientUserText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val snapshot = sessionSnapshot() ?: return

        scope.launch {
            sendMutex.withLock {
                if (!isCurrent(snapshot)) return@withLock
                runCatching {
                    snapshot.session.send(
                        content(role = "user") { text(trimmed) },
                        turnComplete = true
                    )
                }.onFailure { t ->
                    if (isCurrent(snapshot)) {
                        snapshot.listener.onFailure(
                            formatError(t, "text send failed"),
                            isTransientError(t)
                        )
                    }
                }
            }
        }
    }

    fun sendToolResponses(
        expectedGeneration: Long,
        responses: List<Pair<GeminiLiveClient.FunctionCallItem, JsonObject>>
    ) {
        if (responses.isEmpty()) return
        val snapshot = sessionSnapshot() ?: return
        if (snapshot.generation != expectedGeneration) return

        val parts = responses.map { (call, gsonResult) ->
            FunctionResponsePart(
                name = call.name,
                response = LiveJsonBridge.toFunctionResponsePayload(gsonResult),
                id = call.id.takeIf { it.isNotEmpty() }
            )
        }

        scope.launch {
            sendMutex.withLock {
                if (!isCurrent(snapshot)) return@withLock
                runCatching {
                    snapshot.session.sendFunctionResponse(parts)
                }.onFailure { t ->
                    if (isCurrent(snapshot)) {
                        snapshot.listener.onFailure(
                            formatError(t, "tool response failed"),
                            isTransientError(t)
                        )
                    }
                }
            }
        }
    }

    fun currentGeneration(): Long = guard.currentGeneration()

    fun close() {
        val (oldSession, job) = synchronized(sessionStateLock) {
            guard.closeSession()
            listenerRef = null
            activeGeneration = -1L
            val session = activeSession.also { activeSession = null }
            val collector = receiveJob.also { receiveJob = null }
            session to collector
        }
        job?.cancel()
        if (oldSession != null) {
            scope.launch {
                runCatching { oldSession.stopReceiving() }
                runCatching { oldSession.close() }
            }
        }
    }

    private fun toFunctionCallItem(call: FunctionCallPart): GeminiLiveClient.FunctionCallItem? {
        val name = call.name.trim()
        if (name.isEmpty()) return null
        return GeminiLiveClient.FunctionCallItem(
            id = call.id.orEmpty(),
            name = name,
            args = LiveJsonBridge.toGsonObject(call.args)
        )
    }

    private fun formatError(t: Throwable, fallback: String): String {
        val raw = t.message?.trim().orEmpty()
        val lower = raw.lowercase()
        return when {
            lower.contains("unable to resolve host") || lower.contains("unknownhost") || lower.contains("no address associated") ->
                "No internet connection. Check your network and try again."
            lower.contains("app check") || lower.contains("integrity") || lower.contains("403") ->
                "Firebase App Check denied. Turn off Firebase Live (beta) in Settings to use your API key."
            lower.contains("channel was closed") ->
                "Live server closed the connection. Turn off Firebase Live (beta) in Settings to use your API key."
            lower.contains("timeout") ->
                "Connection timed out. Please check your internet and try again."
            raw.isNotBlank() -> raw.take(120)
            else -> fallback
        }
    }

    private fun isTransientError(t: Throwable): Boolean {
        val msg = t.message?.lowercase().orEmpty()
        return t is IOException ||
            msg.contains("429") ||
            msg.contains("503") ||
            msg.contains("500") ||
            msg.contains("timeout") ||
            msg.contains("unavailable") ||
            msg.contains("going away")
    }

    companion object {
        private const val MAX_PENDING_AUDIO_FRAMES = 5 // 5 × 20 ms = 100 ms maximum queued mic audio.
    }
}
