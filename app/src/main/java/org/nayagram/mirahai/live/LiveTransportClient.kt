package org.nayagram.mirahai.live

import android.content.Context
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope

/**
 * Unifies one live session instance over either the legacy OkHttp WebSocket
 * (`GeminiLiveClient`, default fallback) or the opt-in Firebase AI Logic Live
 * adapter (`FirebaseLiveVoiceAdapter`, `gemini-4-live`).
 *
 * Each connection gets its own `LiveTransportClient` instance so callers can
 * compare `currentClient === sourceClient` and bind tool responses strictly
 * to the originating session.
 */
class LiveTransportClient(
    val transport: LiveVoiceTransport,
    context: Context,
    scope: CoroutineScope
) {
    private val legacyClient: GeminiLiveClient? =
        if (transport == LiveVoiceTransport.LEGACY_WEBSOCKET) GeminiLiveClient() else null

    private val firebaseAdapter: FirebaseLiveVoiceAdapter? =
        if (transport == LiveVoiceTransport.FIREBASE_AI_LOGIC) {
            FirebaseLiveVoiceAdapter(context = context, scope = scope)
        } else {
            null
        }

    @Volatile private var firebaseGeneration: Long = -1L

    fun connect(
        apiKey: String?,
        voiceName: String,
        systemInstruction: String,
        languageCode: String?,
        includeTools: Boolean,
        listener: GeminiLiveClient.Listener
    ) {
        when (transport) {
            LiveVoiceTransport.LEGACY_WEBSOCKET -> {
                val cleaned = apiKey?.trim().orEmpty()
                if (cleaned.isEmpty()) {
                    listener.onFailure("add your api key in settings", isTransient = false)
                    return
                }
                legacyClient?.connect(
                    apiKey = cleaned,
                    voiceName = voiceName,
                    systemInstruction = systemInstruction,
                    includeTools = includeTools,
                    listener = listener
                )
            }

            LiveVoiceTransport.FIREBASE_AI_LOGIC -> {
                firebaseGeneration = firebaseAdapter?.connect(
                    voiceName = voiceName,
                    systemInstruction = systemInstruction,
                    languageCode = languageCode,
                    includeTools = includeTools,
                    listener = listener
                ) ?: -1L
            }
        }
    }

    fun sendAudioChunk(pcmBytes: ByteArray) {
        legacyClient?.sendAudioChunk(pcmBytes)
        firebaseAdapter?.sendAudioChunk(pcmBytes)
    }

    fun sendClientUserText(text: String) {
        legacyClient?.sendClientUserText(text)
        firebaseAdapter?.sendClientUserText(text)
    }

    fun sendToolResponses(responses: List<Pair<GeminiLiveClient.FunctionCallItem, JsonObject>>) {
        legacyClient?.sendToolResponses(responses)
        val gen = firebaseGeneration
        if (gen > 0L) {
            firebaseAdapter?.sendToolResponses(gen, responses)
        }
    }

    fun close(code: Int = 1000, reason: String = "client_close") {
        firebaseGeneration = -1L
        legacyClient?.close(code, reason)
        firebaseAdapter?.close()
    }
}
