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
        val turns = messages
            .filter { (role, text) ->
                (role == "user" || role == "assistant") && text.isNotBlank()
            }
            .takeLast(MAX_TURNS)

        // Build from newest to oldest so the character budget never cuts a
        // speaker label or leaves a partial older turn at the start.
        val selected = ArrayList<String>()
        var usedChars = 0

        for ((role, text) in turns.asReversed()) {
            val speaker = if (role == "user") "User" else "Assistant"
            val line = "$speaker: $text"
            val separatorChars = if (selected.isEmpty()) 0 else 2
            val remaining = MAX_CHARS - usedChars - separatorChars
            if (remaining <= 0) break

            if (line.length <= remaining) {
                selected.add(0, line)
                usedChars += separatorChars + line.length
                continue
            }

            // If the newest turn alone is oversized, keep its ending (the
            // most recent context) while retaining an explicit speaker label.
            if (selected.isEmpty()) {
                val marker = "$speaker: [earlier message content omitted] "
                val textBudget = (remaining - marker.length).coerceAtLeast(0)
                if (textBudget > 0) {
                    selected.add(marker + text.takeLast(textBudget))
                } else {
                    selected.add("$speaker:".take(remaining))
                }
            }
            break
        }

        return selected.joinToString("\n\n").takeIf { it.isNotBlank() }
    }
}
