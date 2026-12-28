package org.nayagram.mirahai.data

/**
 * Core app-wide constants for wake phrases, Gemini Live model/endpoint, and voices.
 */
object JarvisConstants {
    // Exact finalized Mirah-branded wake phrases accepted by the constrained Vosk grammar.
    val WAKE_PHRASES: List<String> = listOf(
        "hey mirah",
        "ok mirah",
        "mirah"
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

    /** Returns the canonical built-in voice name, or null for unsupported input. */
    fun resolveVoiceName(input: String): String? {
        val candidate = input.trim()
        if (candidate.isEmpty()) return null
        return ALL_VOICES.firstOrNull { it.equals(candidate, ignoreCase = true) }
    }
}
