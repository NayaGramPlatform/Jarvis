package org.nayagram.mirahai.cursor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.nayagram.mirahai.data.ActivityEventSanitizer
import java.util.concurrent.atomic.AtomicLong

enum class CursorState {
    IDLE,
    PREPARING,
    MOVING,
    HOVERING,
    CLICKING,
    EXECUTING,
    WAITING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isTerminal: Boolean
        get() = this == IDLE || this == COMPLETED || this == FAILED || this == CANCELLED
}

/**
 * Structured, privacy-safe event driving both the in-app Compose cursor and the
 * optional Accessibility overlay cursor. Only created from real pipeline events.
 */
data class ActionCursorEvent(
    val actionId: Long = 0L,
    val targetApp: String = "",
    val targetDescription: String = "",
    val actionType: String = "",
    val state: CursorState = CursorState.IDLE,
    val timestampMs: Long = System.currentTimeMillis(),
    val resultStatus: String = "",
    val screenX: Float? = null,
    val screenY: Float? = null,
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.5f,
    val isCrossAppTransition: Boolean = false
) {
    companion object {
        val IDLE = ActionCursorEvent(state = CursorState.IDLE, timestampMs = 0L)
    }
}

object ActionCursorSanitizer {
    fun cleanDescription(raw: String?): String =
        ActivityEventSanitizer.sanitize(raw, maxChars = 48)
}

/**
 * Thread-safe event controller enforcing:
 * - Real action events only (no random wandering).
 * - Duplicate suppression for repeated identical events in a tight window.
 * - No fake CLICKING animation after a FAILED or CANCELLED state for the same actionId.
 * - Clean idle reset & user preference respect (animationsEnabled / reducedMotion).
 */
class ActionCursorController(
    private val duplicateWindowMs: Long = 160L
) {
    private val idCounter = AtomicLong(1L)
    private val lock = Any()
    private val _currentEvent = MutableStateFlow(ActionCursorEvent.IDLE)
    val currentEventFlow: StateFlow<ActionCursorEvent> = _currentEvent.asStateFlow()

    private val _history = MutableStateFlow<List<ActionCursorEvent>>(emptyList())
    val historyFlow: StateFlow<List<ActionCursorEvent>> = _history.asStateFlow()

    private var lastSignature: String = ""
    private var lastTimestampMs: Long = 0L
    private var lastFailedActionId: Long = -1L

    fun nextActionId(): Long = idCounter.getAndIncrement()

    fun emit(
        rawEvent: ActionCursorEvent,
        animationsEnabled: Boolean = true,
        reducedMotion: Boolean = false
    ): Boolean {
        val safeEvent = rawEvent.copy(
            actionId = if (rawEvent.actionId > 0L) rawEvent.actionId else idCounter.getAndIncrement(),
            targetApp = ActionCursorSanitizer.cleanDescription(rawEvent.targetApp),
            targetDescription = ActionCursorSanitizer.cleanDescription(rawEvent.targetDescription),
            actionType = ActionCursorSanitizer.cleanDescription(rawEvent.actionType),
            resultStatus = ActionCursorSanitizer.cleanDescription(rawEvent.resultStatus),
            normalizedX = rawEvent.normalizedX.coerceIn(0.06f, 0.94f),
            normalizedY = rawEvent.normalizedY.coerceIn(0.08f, 0.92f)
        )

        synchronized(lock) {
            if (!animationsEnabled || reducedMotion) {
                if (_currentEvent.value.state != CursorState.IDLE) {
                    _currentEvent.value = ActionCursorEvent.IDLE
                }
                return false
            }
            // Never emit a fake CLICKING visual for an action that already failed or was cancelled.
            if (safeEvent.state == CursorState.CLICKING && safeEvent.actionId == lastFailedActionId) {
                return false
            }
            val sig = "${safeEvent.actionId}:${safeEvent.actionType}:${safeEvent.state}:${safeEvent.targetDescription}:${safeEvent.screenX}:${safeEvent.screenY}"
            if (sig == lastSignature && (safeEvent.timestampMs - lastTimestampMs) in 0L..duplicateWindowMs) {
                return false
            }
            lastSignature = sig
            lastTimestampMs = safeEvent.timestampMs
            if (safeEvent.state == CursorState.FAILED || safeEvent.state == CursorState.CANCELLED) {
                lastFailedActionId = safeEvent.actionId
            }
            _currentEvent.value = safeEvent
            val nextHist = ArrayList<ActionCursorEvent>(minOf(_history.value.size + 1, MAX_HISTORY))
            nextHist.add(safeEvent)
            for (item in _history.value) {
                if (nextHist.size >= MAX_HISTORY) break
                nextHist.add(item)
            }
            _history.value = nextHist
            return true
        }
    }

    fun clear() {
        synchronized(lock) {
            lastSignature = ""
            lastTimestampMs = 0L
            lastFailedActionId = -1L
            _currentEvent.value = ActionCursorEvent.IDLE
        }
    }

    companion object {
        private const val MAX_HISTORY = 32
    }
}
