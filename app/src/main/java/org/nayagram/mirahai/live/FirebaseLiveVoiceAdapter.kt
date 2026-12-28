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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    private val guard = LiveSessionGenerationGuard()

    @Volatile private var activeSession: LiveSession? = null
    @Volatile private var receiveJob: Job? = null
    @Volatile private var listenerRef: GeminiLiveClient.Listener? = null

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
        val generation = guard.beginSession()
        val setupNotified = AtomicBoolean(false)
        listenerRef = listener

        scope.launch {
            try {
                val liveModel = createLiveModel(
                    voiceName = resolvedVoice,
                    systemInstruction = systemInstruction,
                    languageCode = languageCode,
                    includeTools = includeTools
                )

                val session = liveModel.connect()
                if (!guard.isCurrent(generation)) {
                    runCatching { session.close() }
                    return@launch
                }

                activeSession = session
                if (setupNotified.compareAndSet(false, true)) {
                    listener.onSetupComplete()
                }

                receiveJob = scope.launch {
                    collectResponses(session, generation, setupNotified, listener)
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
        val session = activeSession ?: return
        val generation = guard.currentGeneration()
        if (!guard.isCurrent(generation)) return

        scope.launch {
            sendMutex.withLock {
                if (!guard.isCurrent(generation)) return@withLock
                runCatching {
                    session.sendAudioRealtime(
                        InlineData(
                            data = pcmBytes,
                            mimeType = LiveTransportConfig.INPUT_AUDIO_MIME_TYPE
                        )
                    )
                }.onFailure { t ->
                    if (guard.isCurrent(generation)) {
                        listenerRef?.onFailure(
                            formatError(t, "audio send failed"),
                            isTransientError(t)
                        )
                    }
                }
            }
        }
    }

    fun sendClientUserText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val session = activeSession ?: return
        val generation = guard.currentGeneration()
        if (!guard.isCurrent(generation)) return

        scope.launch {
            sendMutex.withLock {
                if (!guard.isCurrent(generation)) return@withLock
                runCatching {
                    session.send(
                        content(role = "user") { text(trimmed) },
                        turnComplete = true
                    )
                }.onFailure { t ->
                    if (guard.isCurrent(generation)) {
                        listenerRef?.onFailure(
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
        val session = activeSession ?: return
        if (!guard.isCurrent(expectedGeneration)) return

        val parts = responses.map { (call, gsonResult) ->
            FunctionResponsePart(
                name = call.name,
                response = LiveJsonBridge.toFunctionResponsePayload(gsonResult),
                id = call.id.takeIf { it.isNotEmpty() }
            )
        }

        scope.launch {
            sendMutex.withLock {
                if (!guard.isCurrent(expectedGeneration)) return@withLock
                runCatching {
                    session.sendFunctionResponse(parts)
                }.onFailure { t ->
                    if (guard.isCurrent(expectedGeneration)) {
                        listenerRef?.onFailure(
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
        guard.closeSession()
        listenerRef = null

        val job = receiveJob
        receiveJob = null
        job?.cancel()

        val oldSession = activeSession
        activeSession = null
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
        return t.message?.take(32)?.lowercase()?.ifBlank { fallback } ?: fallback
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
}
