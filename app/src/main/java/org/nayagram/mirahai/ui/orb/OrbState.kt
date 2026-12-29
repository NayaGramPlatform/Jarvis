package org.nayagram.mirahai.ui.orb

/**
 * Distinct visual and interaction states driving the 3D Jarvis Voice Orbit.
 */
enum class OrbState {
    STANDBY,
    LISTENING,
    THINKING,
    SPEAKING,
    EXECUTING,
    SUCCESS,
    ERROR;

    fun statusLabel(): String = name.lowercase()
}
