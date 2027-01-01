package org.nayagram.mirahai.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.BrandTypography
import java.util.Locale

/**
 * Centralized Voice Session Manager shared equally across Mirah AI, Maya AI, and Azir AI.
 *
 * Enforces:
 * - Single active speech-output engine at a time (prevents Gemini Live + TTS overlap).
 * - Duplicate response suppression within a short turn window.
 * - Generation-token cancellation so stale audio/subtitles never leak into a new turn.
 * - Clear diagnostic states with mandatory human-readable failure reasons.
 * - Real-time active-speaker & subtitle feed for the Home screen Live Subtitle Stage.
 * - Persona-consistent voice delivery profiles (Conversation, Storytelling, Melodic Spoken).
 */
class VoiceSessionManager(
    private val duplicateWindowMs: Long = 1_500L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    enum class OutputEngine {
        NONE,
        GEMINI_LIVE,
        ANDROID_TTS
    }

    enum class VoiceDiagnosticState {
        IDLE,
        LISTENING,
        PROCESSING,
        SPEAKING,
        INTERRUPTED,
        RECOVERING,
        FAILED
    }

    enum class ActiveSpeaker {
        NONE,
        USER,
        ASSISTANT
    }

    enum class DeliveryMode(val displayLabel: String, val styleHint: String) {
        CONVERSATION(
            displayLabel = "Natural Chat",
            styleHint = "Use natural human-like pacing, clear Bengali and English pronunciation, and brief thoughtful pauses. Never rush sentences."
        ),
        STORYTELLING(
            displayLabel = "Storytelling",
            styleHint = "Narrate expressively like a warm storyteller: use context-aware pauses, gentle emotional variation, and distinct tone shifts for character dialogue. Avoid monotonous reading."
        ),
        MELODIC_SPOKEN(
            displayLabel = "Creative Melodic",
            styleHint = "Deliver original creative rhythmic or softly melodic spoken phrasing when requested. Never reproduce copyrighted song lyrics, and be honest if only spoken voice synthesis is available."
        )
    }

    data class PersonaVoiceProfile(
        val persona: AssistantPersona,
        val displayName: String,
        val assignedVoice: String,
        val deliveryTone: String
    )

    data class VoiceSubtitleState(
        val activeSpeaker: ActiveSpeaker = ActiveSpeaker.NONE,
        val userText: String = "",
        val assistantText: String = "",
        val diagnosticState: VoiceDiagnosticState = VoiceDiagnosticState.IDLE,
        val errorReason: String = "",
        val activeEngine: OutputEngine = OutputEngine.NONE,
        val deliveryMode: DeliveryMode = DeliveryMode.CONVERSATION,
        val generationId: Long = 0L,
        val updatedAtMs: Long = 0L
    )

    private val lock = Any()
    private var generation = 0L
    private var lastAssistantSignature = ""
    private var lastAssistantAtMs = 0L

    private val _state = MutableStateFlow(VoiceSubtitleState())
    val stateFlow: StateFlow<VoiceSubtitleState> = _state.asStateFlow()

    /** Starts a fresh output turn, cancelling any prior engine/turn immediately. */
    fun beginOutput(
        engine: OutputEngine,
        persona: AssistantPersona = AssistantPersona.MIRAH,
        textPreview: String = "",
        deliveryMode: DeliveryMode = _state.value.deliveryMode
    ): Long? = synchronized(lock) {
        val now = clockMs()
        val norm = textPreview.trim().lowercase(Locale.US)
        if (norm.isNotEmpty() && norm == lastAssistantSignature && (now - lastAssistantAtMs) in 0L..duplicateWindowMs) {
            return null // Duplicate suppression: do not speak the same response twice.
        }
        generation += 1L
        if (norm.isNotEmpty()) {
            lastAssistantSignature = norm
            lastAssistantAtMs = now
        }
        val cur = _state.value
        _state.value = cur.copy(
            activeSpeaker = ActiveSpeaker.ASSISTANT,
            assistantText = if (textPreview.isNotBlank()) textPreview.trim().takeLast(MAX_SUBTITLE_CHARS) else cur.assistantText,
            diagnosticState = VoiceDiagnosticState.SPEAKING,
            errorReason = "",
            activeEngine = engine,
            deliveryMode = deliveryMode,
            generationId = generation,
            updatedAtMs = now
        )
        generation
    }

    /** Returns true only if the given engine & generation still own active speech output. */
    fun isOutputOwner(engine: OutputEngine, generationId: Long): Boolean = synchronized(lock) {
        val cur = _state.value
        cur.activeEngine == engine && cur.generationId == generationId && cur.diagnosticState == VoiceDiagnosticState.SPEAKING
    }

    fun onUserSpeechChunk(text: String) = synchronized(lock) {
        val cleaned = TranscriptSanityFilter.sanitizeChunk(text)
        if (cleaned.isEmpty()) return@synchronized
        val cur = _state.value
        val combined = if (cur.activeSpeaker == ActiveSpeaker.USER && cur.userText.isNotBlank()) {
            "${cur.userText} $cleaned"
        } else {
            cleaned
        }.takeLast(MAX_SUBTITLE_CHARS)
        _state.value = cur.copy(
            activeSpeaker = ActiveSpeaker.USER,
            userText = combined,
            diagnosticState = VoiceDiagnosticState.LISTENING,
            errorReason = "",
            activeEngine = OutputEngine.NONE,
            updatedAtMs = clockMs()
        )
    }

    fun onAssistantSpeechChunk(text: String) = synchronized(lock) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return@synchronized
        val cur = _state.value
        val combined = if (cur.activeSpeaker == ActiveSpeaker.ASSISTANT && cur.assistantText.isNotBlank()) {
            "${cur.assistantText} $cleaned"
        } else {
            cleaned
        }.takeLast(MAX_SUBTITLE_CHARS)
        _state.value = cur.copy(
            activeSpeaker = ActiveSpeaker.ASSISTANT,
            assistantText = combined,
            diagnosticState = VoiceDiagnosticState.SPEAKING,
            errorReason = "",
            updatedAtMs = clockMs()
        )
    }

    fun setDiagnosticState(next: VoiceDiagnosticState, reason: String = "") = synchronized(lock) {
        val cur = _state.value
        val safeReason = when {
            next == VoiceDiagnosticState.FAILED && reason.isBlank() ->
                "Voice connection interrupted. Check your microphone permission or internet and try again."
            next == VoiceDiagnosticState.RECOVERING && reason.isBlank() ->
                "Reconnecting voice session…"
            next == VoiceDiagnosticState.INTERRUPTED && reason.isBlank() ->
                "Response paused — listening to you."
            else -> reason.trim().take(120)
        }
        val nextSpeaker = when (next) {
            VoiceDiagnosticState.LISTENING -> ActiveSpeaker.USER
            VoiceDiagnosticState.SPEAKING -> ActiveSpeaker.ASSISTANT
            VoiceDiagnosticState.IDLE, VoiceDiagnosticState.FAILED -> ActiveSpeaker.NONE
            else -> cur.activeSpeaker
        }
        val nextEngine = if (next == VoiceDiagnosticState.SPEAKING) cur.activeEngine else OutputEngine.NONE
        _state.value = cur.copy(
            activeSpeaker = nextSpeaker,
            diagnosticState = next,
            errorReason = safeReason,
            activeEngine = nextEngine,
            updatedAtMs = clockMs()
        )
    }

    /** Immediate user interruption: invalidates stale output generation & resets audio owner. */
    fun interrupt(): Long = synchronized(lock) {
        generation += 1L
        val cur = _state.value
        _state.value = cur.copy(
            activeSpeaker = ActiveSpeaker.USER,
            diagnosticState = VoiceDiagnosticState.INTERRUPTED,
            errorReason = "Response stopped — listening to you.",
            activeEngine = OutputEngine.NONE,
            generationId = generation,
            updatedAtMs = clockMs()
        )
        generation
    }

    fun setDeliveryMode(mode: DeliveryMode) = synchronized(lock) {
        _state.value = _state.value.copy(deliveryMode = mode, updatedAtMs = clockMs())
    }

    fun clearToIdle() = synchronized(lock) {
        generation += 1L
        lastAssistantSignature = ""
        lastAssistantAtMs = 0L
        _state.value = VoiceSubtitleState(
            deliveryMode = _state.value.deliveryMode,
            generationId = generation,
            updatedAtMs = clockMs()
        )
    }

    /**
     * Rejects obvious unrelated foreign-script noise hallucinations (e.g., stray Hangul,
     * Kana, CJK, or Cyrillic emitted on background noise) while preserving Bengali,
     * English, Banglish, digits, and punctuation completely intact.
     */
    object TranscriptSanityFilter {
        fun isUnexpectedHallucinationChar(ch: Char): Boolean {
            val code = ch.code
            return code in 0xAC00..0xD7AF || // Hangul Syllables (Korean)
                code in 0x1100..0x11FF ||    // Hangul Jamo
                code in 0x3130..0x318F ||    // Hangul Compatibility Jamo
                code in 0x3040..0x30FF ||    // Hiragana & Katakana (Japanese)
                code in 0x4E00..0x9FFF ||    // CJK Unified Ideographs
                code in 0x0400..0x04FF       // Cyrillic
        }

        fun shouldAcceptChunk(raw: String): Boolean = sanitizeChunk(raw).isNotEmpty()

        fun sanitizeChunk(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            val hasUnexpected = trimmed.any(::isUnexpectedHallucinationChar)
            if (!hasUnexpected) return trimmed
            val keptTokens = trimmed.split(Regex("\\s+"))
                .filter { token -> token.isNotEmpty() && token.none(::isUnexpectedHallucinationChar) }
            return keptTokens.joinToString(" ").trim()
        }
    }

    companion object {
        private const val MAX_SUBTITLE_CHARS = 220

        fun profileFor(persona: AssistantPersona): PersonaVoiceProfile = when (persona) {
            AssistantPersona.MIRAH -> PersonaVoiceProfile(
                persona = persona,
                displayName = BrandTypography.formatDisplayName(persona.displayName),
                assignedVoice = persona.voiceName,
                deliveryTone = "warm, thoughtful, gentle, and expressive"
            )
            AssistantPersona.JARIF -> PersonaVoiceProfile(
                persona = persona,
                displayName = BrandTypography.formatDisplayName(persona.displayName),
                assignedVoice = persona.voiceName,
                deliveryTone = "friendly, lively, clear, and expressive"
            )
            AssistantPersona.AZIR -> PersonaVoiceProfile(
                persona = persona,
                displayName = BrandTypography.formatDisplayName(persona.displayName),
                assignedVoice = persona.voiceName,
                deliveryTone = "confident, composed, and helpful"
            )
        }

        fun buildDeliveryPromptBlock(persona: AssistantPersona, mode: DeliveryMode): String {
            val profile = profileFor(persona)
            return buildString {
                appendLine("VOICE DELIVERY & PERSONA CONSISTENCY")
                appendLine("- Active voice persona: ${profile.displayName} (tone: ${profile.deliveryTone}). Keep this identity and voice style consistent.")
                appendLine("- Active delivery mode: ${mode.displayLabel}. ${mode.styleHint}")
                appendLine("- Story narration rule: when telling a story, narrate smoothly with natural pauses and subtle character expression.")
                append("- Music/song rule: never reproduce copyrighted lyrics; if melodic synthesis isn't supported, offer original spoken verse honestly.")
            }
        }
    }
}
