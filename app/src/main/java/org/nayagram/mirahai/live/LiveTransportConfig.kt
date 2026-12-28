package org.nayagram.mirahai.live

import org.nayagram.mirahai.data.JarvisConstants

enum class LiveVoiceTransport {
    LEGACY_WEBSOCKET,
    FIREBASE_AI_LOGIC
}

/**
 * Keeps the Firebase AI Logic Live API prototype strictly opt-in while the
 * legacy OkHttp WebSocket client (`GeminiLiveClient`) remains the default
 * production fallback until real-device parity and Preview SLA checks pass.
 */
object LiveTransportConfig {
    const val DEFAULT_USE_FIREBASE_LIVE: Boolean = false
    const val FIREBASE_LIVE_MODEL: String = "gemini-4-live"
    val LEGACY_LIVE_MODEL: String get() = JarvisConstants.GEMINI_MODEL
    const val INPUT_AUDIO_MIME_TYPE: String = "audio/pcm;rate=16000"
    const val OUTPUT_AUDIO_SAMPLE_RATE_HZ: Int = 24_000

    fun resolveTransport(useFirebaseLive: Boolean): LiveVoiceTransport {
        return if (useFirebaseLive) {
            LiveVoiceTransport.FIREBASE_AI_LOGIC
        } else {
            LiveVoiceTransport.LEGACY_WEBSOCKET
        }
    }

    fun requiresApiKey(transport: LiveVoiceTransport): Boolean {
        return transport == LiveVoiceTransport.LEGACY_WEBSOCKET
    }

    fun isVoiceReady(useFirebaseLive: Boolean, apiKey: String?): Boolean {
        val transport = resolveTransport(useFirebaseLive)
        return !requiresApiKey(transport) || !apiKey.isNullOrBlank()
    }

    fun speechLanguageCode(languagePreference: String): String? {
        return when (languagePreference.trim().lowercase()) {
            "bn" -> "bn-BD"
            "en" -> "en-US"
            else -> null
        }
    }
}
