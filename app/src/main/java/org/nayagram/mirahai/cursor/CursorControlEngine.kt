package org.nayagram.mirahai.cursor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unified AI + Human Cursor Control Engine (Phase 13).
 *
 * Supports:
 * - Strict 6-stage action lifecycle: OBSERVE -> UNDERSTAND -> RESOLVE_TARGET -> VALIDATE -> EXECUTE -> VERIFY.
 * - Confidence threshold checks (refuses low-confidence guessing).
 * - Immediate human takeover when the user touches/drags the manual pointer.
 * - Clear Resume AI and Stop controls.
 * - Stale-screen, rotation, dialog, and foreground-app-change invalidation.
 * - Zero fake clicks or unrequested background cursor wandering.
 *
 * Android Platform Boundary:
 * - Operates only inside Mirah-owned surfaces and via user-authorized Accessibility
 *   Service node targeting where legitimate cross-app control is permitted.
 */
class CursorControlEngine(
    private val minTargetConfidence: Float = DEFAULT_MIN_CONFIDENCE,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    enum class ControlOwner {
        AI,
        USER,
        PAUSED,
        STOPPED
    }

    enum class ActionStage {
        OBSERVE,
        UNDERSTAND,
        RESOLVE_TARGET,
        VALIDATE,
        EXECUTE,
        VERIFY
    }

    data class CursorControlState(
        val owner: ControlOwner = ControlOwner.AI,
        val stage: ActionStage = ActionStage.OBSERVE,
        val manualModeEnabled: Boolean = false,
        val pointerNormX: Float = 0.5f,
        val pointerNormY: Float = 0.65f,
        val activeApp: String = "",
        val screenRotation: Int = 0,
        val lastScreenSignature: String = "",
        val lastMessage: String = "",
        val updatedAtMs: Long = 0L
    )

    sealed interface ValidationResult {
        data object Valid : ValidationResult
        data class Rejected(val reason: String) : ValidationResult
    }

    private val lock = Any()
    private val _state = MutableStateFlow(CursorControlState())
    val stateFlow: StateFlow<CursorControlState> = _state.asStateFlow()

    fun setManualMode(enabled: Boolean) = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            manualModeEnabled = enabled,
            owner = if (enabled) ControlOwner.USER else ControlOwner.AI,
            lastMessage = if (enabled) "Manual cursor control active" else "AI cursor control ready",
            updatedAtMs = clockMs()
        )
    }

    /** Immediate user takeover when touching or dragging the pointer on screen. */
    fun onUserTakeover(normX: Float, normY: Float) = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            owner = ControlOwner.USER,
            manualModeEnabled = true,
            pointerNormX = normX.coerceIn(0.05f, 0.95f),
            pointerNormY = normY.coerceIn(0.06f, 0.92f),
            lastMessage = "You control cursor — AI paused",
            updatedAtMs = clockMs()
        )
    }

    fun resumeAi() = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            owner = ControlOwner.AI,
            manualModeEnabled = false,
            stage = ActionStage.OBSERVE,
            lastMessage = "AI resumed — refreshing screen",
            updatedAtMs = clockMs()
        )
    }

    fun stopAll() = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            owner = ControlOwner.STOPPED,
            stage = ActionStage.OBSERVE,
            lastMessage = "Automation stopped",
            updatedAtMs = clockMs()
        )
    }

    fun updateObservation(app: String, signature: String, rotation: Int) = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            activeApp = app,
            lastScreenSignature = signature,
            screenRotation = rotation,
            stage = ActionStage.OBSERVE,
            updatedAtMs = clockMs()
        )
    }

    /**
     * Validates an AI-initiated action strictly before execution.
     * Prevents wrong clicks after user takeover, rotation, dialog popup,
     * foreground app switch, stale screen signature, or low confidence.
     */
    fun validateAiAction(
        targetConfidence: Float,
        currentApp: String,
        currentSignature: String,
        currentRotation: Int,
        dialogAppearedUnexpectedly: Boolean = false
    ): ValidationResult = synchronized(lock) {
        val cur = _state.value
        when {
            cur.owner == ControlOwner.STOPPED ->
                ValidationResult.Rejected("Automation stopped by user.")
            cur.owner == ControlOwner.USER || cur.manualModeEnabled ->
                ValidationResult.Rejected("User currently controls the cursor. Tap Resume AI to continue.")
            cur.owner == ControlOwner.PAUSED ->
                ValidationResult.Rejected("AI control is paused.")
            targetConfidence < minTargetConfidence ->
                ValidationResult.Rejected("Target confidence is too low (${(targetConfidence * 100).toInt()}%). Ask user to clarify.")
            cur.activeApp.isNotBlank() && !cur.activeApp.equals(currentApp, ignoreCase = true) ->
                ValidationResult.Rejected("Foreground app changed from '${cur.activeApp}' to '$currentApp'. Re-observe first.")
            cur.screenRotation != currentRotation ->
                ValidationResult.Rejected("Screen rotated. Previous coordinates are invalid — re-observe first.")
            dialogAppearedUnexpectedly ->
                ValidationResult.Rejected("Unexpected dialog appeared. Re-observe screen before acting.")
            cur.lastScreenSignature.isNotBlank() && cur.lastScreenSignature != currentSignature ->
                ValidationResult.Rejected("Screen changed since last observation. Refresh context first.")
            else -> {
                _state.value = cur.copy(stage = ActionStage.VALIDATE, updatedAtMs = clockMs())
                ValidationResult.Valid
            }
        }
    }

    fun recordStage(stage: ActionStage, normX: Float? = null, normY: Float? = null, message: String = "") = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            stage = stage,
            pointerNormX = normX?.coerceIn(0.05f, 0.95f) ?: cur.pointerNormX,
            pointerNormY = normY?.coerceIn(0.06f, 0.92f) ?: cur.pointerNormY,
            lastMessage = if (message.isNotBlank()) message else cur.lastMessage,
            updatedAtMs = clockMs()
        )
    }

    companion object {
        const val DEFAULT_MIN_CONFIDENCE = 0.65f
    }
}
