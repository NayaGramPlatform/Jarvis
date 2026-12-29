package org.nayagram.mirahai.live

import org.nayagram.mirahai.data.ActivityEventSanitizer

/**
 * Thread-safe, bounded rolling transcript of recent live voice turns so AI
 * characters retain conversational continuity across reconnects, voice/persona
 * switches, and restarts without persisting raw private audio or secrets.
 */
class LiveConversationMemory(
    private val maxTurns: Int = DEFAULT_MAX_TURNS,
    private val maxChars: Int = DEFAULT_MAX_CHARS
) {
    data class Turn(val isUser: Boolean, val text: String)

    private val lock = Any()
    private val turns = ArrayDeque<Turn>()

    fun appendUserTurn(rawText: String) {
        append(isUser = true, rawText = rawText)
    }

    fun appendAssistantTurn(rawText: String) {
        append(isUser = false, rawText = rawText)
    }

    private fun append(isUser: Boolean, rawText: String) {
        val cleaned = ActivityEventSanitizer.sanitize(rawText, maxChars = 420)
        if (cleaned.isBlank()) return
        synchronized(lock) {
            val last = turns.lastOrNull()
            if (last != null && last.isUser == isUser && last.text == cleaned) {
                return
            }
            turns.addLast(Turn(isUser = isUser, text = cleaned))
            while (turns.size > maxTurns) {
                turns.removeFirst()
            }
        }
    }

    fun buildPromptContext(): String = synchronized(lock) {
        if (turns.isEmpty()) return@synchronized ""
        val selected = ArrayList<String>(turns.size)
        var used = 0
        for (turn in turns.asReversed()) {
            val label = if (turn.isUser) "User" else "Assistant"
            val line = "$label: ${turn.text}"
            val sep = if (selected.isEmpty()) 0 else 1
            if (used + sep + line.length > maxChars) break
            selected.add(0, line)
            used += sep + line.length
        }
        selected.joinToString("\n")
    }

    fun size(): Int = synchronized(lock) { turns.size }

    fun clear() {
        synchronized(lock) {
            turns.clear()
        }
    }

    companion object {
        const val DEFAULT_MAX_TURNS = 14
        const val DEFAULT_MAX_CHARS = 2_800
    }
}
