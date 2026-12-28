package org.nayagram.mirahai.live

import org.nayagram.mirahai.ui.orb.OrbState

/**
 * Explicit lifecycle and connection states for a Gemini Live voice session.
 * Mapped cleanly onto [OrbState] so existing orb rendering and tests stay compatible.
 */
enum class LiveVoiceState {
    DISCONNECTED,
    CONNECTING,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR;

    fun isSessionActive(): Boolean = when (this) {
        CONNECTING, LISTENING, THINKING, SPEAKING -> true
        DISCONNECTED, ERROR -> false
    }

    fun statusLabel(): String = name.lowercase()

    fun toOrbState(): OrbState = when (this) {
        DISCONNECTED, ERROR -> OrbState.STANDBY
        CONNECTING, THINKING -> OrbState.THINKING
        LISTENING -> OrbState.LISTENING
        SPEAKING -> OrbState.SPEAKING
    }
}

/**
 * Pure JVM-testable state transitions and error-redaction helpers for Live Voice.
 */
object LiveVoiceSessionPolicy {
    private val SECRET_KEY_REGEX = Regex("""(AIza[0-9A-Za-z_\-]{12,}|ghp_[0-9A-Za-z]{12,}|sk-[0-9A-Za-z_\-]{12,})""")

    fun onSessionStartRequested(current: LiveVoiceState, canStart: Boolean): LiveVoiceState {
        if (!canStart) return LiveVoiceState.ERROR
        if (current.isSessionActive()) return current
        return LiveVoiceState.CONNECTING
    }

    fun onSetupComplete(current: LiveVoiceState): LiveVoiceState {
        return if (current.isSessionActive()) LiveVoiceState.LISTENING else current
    }

    fun onPlaybackChanged(current: LiveVoiceState, isPlaying: Boolean, toolRunning: Boolean): LiveVoiceState {
        if (!current.isSessionActive()) return current
        return when {
            isPlaying -> LiveVoiceState.SPEAKING
            toolRunning -> LiveVoiceState.THINKING
            current == LiveVoiceState.SPEAKING -> LiveVoiceState.LISTENING
            else -> current
        }
    }

    fun onUserInterrupt(current: LiveVoiceState, setupCompleted: Boolean, toolRunning: Boolean): LiveVoiceState {
        if (!current.isSessionActive()) return current
        return when {
            toolRunning -> LiveVoiceState.THINKING
            setupCompleted -> LiveVoiceState.LISTENING
            else -> LiveVoiceState.CONNECTING
        }
    }

    fun onToolExecutionChanged(current: LiveVoiceState, toolRunning: Boolean, isPlaying: Boolean): LiveVoiceState {
        if (!current.isSessionActive()) return current
        return when {
            toolRunning -> LiveVoiceState.THINKING
            isPlaying -> LiveVoiceState.SPEAKING
            else -> LiveVoiceState.LISTENING
        }
    }

    fun onFailure(): LiveVoiceState = LiveVoiceState.ERROR

    fun onStopped(hadError: Boolean): LiveVoiceState =
        if (hadError) LiveVoiceState.ERROR else LiveVoiceState.DISCONNECTED

    fun sanitizeErrorSummary(raw: String?, fallback: String = "connection failed"): String {
        val cleaned = raw
            ?.let { SECRET_KEY_REGEX.replace(it, "[redacted]") }
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            ?.lowercase()
            .orEmpty()
        return if (cleaned.isEmpty()) fallback else cleaned.take(64)
    }

    fun classifyConnectionError(httpCode: Int?, rawMessage: String?): String {
        val msg = rawMessage?.lowercase().orEmpty()
        return when {
            httpCode == 401 || httpCode == 403 || "api key" in msg || "unauthenticated" in msg || "permission" in msg ->
                "invalid api key"
            httpCode == 429 || "quota" in msg || "rate limit" in msg || "resource_exhausted" in msg ->
                "quota limit reached"
            httpCode == 404 || "not found" in msg ->
                "model unavailable"
            httpCode != null && httpCode >= 500 ->
                "server error ($httpCode)"
            "timeout" in msg || "timed out" in msg ->
                "connection timed out"
            httpCode != null ->
                "http $httpCode"
            else ->
                sanitizeErrorSummary(rawMessage, "connection failed")
        }
    }
}
