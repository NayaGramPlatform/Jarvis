package org.nayagram.mirahai.data

/**
 * Core app-wide constants for wake phrases, Gemini Live model/endpoint, and voices.
 */
object JarvisConstants {
    // "Hey Mirah" is the primary branded phrase; legacy aliases remain supported.
    val WAKE_PHRASES: List<String> = listOf(
        "hey mirah",
        "hey jarvis",
        "ok jarvis",
        "jarvis"
    )

    const val GEMINI_MODEL = "models/gemini-3.1-flash-live-preview"
    const val GEMINI_WS_ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    const val DEFAULT_VOICE = "Kore"
    val FEMALE_VOICES: Set<String> = setOf("Kore", "Aoede", "Leda", "Zephyr")
    val ALL_VOICES: List<String> = listOf(
        "Aoede",
        "Charon",
        "Kore",
        "Fenrir",
        "Puck",
        "Leda",
        "Orus",
        "Zephyr"
    )
}
