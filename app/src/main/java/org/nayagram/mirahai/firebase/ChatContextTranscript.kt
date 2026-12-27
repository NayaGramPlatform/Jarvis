package org.nayagram.mirahai.firebase

/**
 * Converts archived text turns into a bounded, single-user context block.
 *
 * Gemini 4 Hydrogen does not accept prefilled model turns, so archived
 * assistant replies are represented as quoted transcript context inside one
 * user Content rather than sent as model-role history entries.
 */
internal object ChatContextTranscript {
    const val MAX_TURNS = 24
    const val MAX_CHARS = 18_000

    fun build(messages: List<Pair<String, String>>): String? {
        val transcript = messages
            .asSequence()
            .filter { (role, text) ->
                (role == "user" || role == "assistant") && text.isNotBlank()
            }
            .takeLast(MAX_TURNS)
            .joinToString("\n\n") { (role, text) ->
                val speaker = if (role == "user") "User" else "Assistant"
                "$speaker: $text"
            }
            .takeLast(MAX_CHARS)

        return transcript.takeIf { it.isNotBlank() }
    }
}
