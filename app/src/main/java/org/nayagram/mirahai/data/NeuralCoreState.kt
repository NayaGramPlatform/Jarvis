package org.nayagram.mirahai.data

import org.nayagram.mirahai.live.LiveVoiceState

/**
 * High-level visual state for the 3D-inspired Cinematic Neural Core.
 * Always reflects genuine application state — never fabricated activity.
 */
enum class NeuralCoreState(
    val label: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val pulseSpeed: Float
) {
    IDLE("Idle", 0xFF38BDF8, 0xFF1D4ED8, 0.18f),
    LISTENING("Listening", 0xFF10B981, 0xFF22D3EE, 0.34f),
    THINKING("Thinking", 0xFF22D3EE, 0xFF60A5FA, 0.58f),
    SPEAKING("Speaking", 0xFF34D399, 0xFF38BDF8, 0.44f),
    EXECUTING("Executing", 0xFF06B6D4, 0xFF10B981, 0.68f),
    RECOVERING("Recovering", 0xFF60A5FA, 0xFFFBBF24, 0.30f),
    ERROR("Attention", 0xFFF59E0B, 0xFFF87171, 0.22f);

    companion object {
        fun resolve(
            liveVoiceState: LiveVoiceState,
            phoneTaskRunning: Boolean,
            isRecovering: Boolean
        ): NeuralCoreState = when {
            isRecovering -> RECOVERING
            liveVoiceState == LiveVoiceState.ERROR -> ERROR
            phoneTaskRunning -> EXECUTING
            liveVoiceState == LiveVoiceState.SPEAKING -> SPEAKING
            liveVoiceState == LiveVoiceState.LISTENING -> LISTENING
            liveVoiceState == LiveVoiceState.CONNECTING || liveVoiceState == LiveVoiceState.THINKING -> THINKING
            else -> IDLE
        }
    }
}
