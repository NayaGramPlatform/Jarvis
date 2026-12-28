package org.nayagram.mirahai.live

import org.nayagram.mirahai.data.JarvisConstants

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
}
