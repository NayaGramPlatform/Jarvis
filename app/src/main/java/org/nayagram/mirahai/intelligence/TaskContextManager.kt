package org.nayagram.mirahai.intelligence

import org.nayagram.mirahai.cursor.ActionCursorSanitizer

/**
 * Thread-safe, temporary, non-sensitive task continuity store (Phase 11).
 *
 * Preserves the user's active goal (e.g. target app, target recipient/video,
 * completed steps, remaining steps, last verified screen) across scrolls and
 * screen transitions without ever storing passwords, OTPs, or message bodies.
 */
class TaskContextManager(
    private val defaultTtlMs: Long = DEFAULT_TTL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    data class TaskContext(
        val originalRequest: String,
        val targetApp: String,
        val targetIdentity: String,
        val currentAction: String,
        val completedSteps: List<String>,
        val remainingSteps: List<String>,
        val lastVerifiedScreen: String,
        val requiredConfirmation: Boolean,
        val createdAtMs: Long,
        val expiresAtMs: Long
    )

    private val lock = Any()
    private var active: TaskContext? = null

    fun startTask(
        originalRequest: String,
        targetApp: String = "",
        targetIdentity: String = "",
        currentAction: String = "",
        remainingSteps: List<String> = emptyList(),
        requiredConfirmation: Boolean = false,
        ttlMs: Long = defaultTtlMs
    ): TaskContext = synchronized(lock) {
        val now = clockMs()
        val ctx = TaskContext(
            originalRequest = ActionCursorSanitizer.cleanDescription(originalRequest).take(120),
            targetApp = ActionCursorSanitizer.cleanDescription(targetApp).take(60),
            targetIdentity = ActionCursorSanitizer.cleanDescription(targetIdentity).take(60),
            currentAction = ActionCursorSanitizer.cleanDescription(currentAction).take(60),
            completedSteps = emptyList(),
            remainingSteps = remainingSteps.map { ActionCursorSanitizer.cleanDescription(it).take(60) }.take(8),
            lastVerifiedScreen = "",
            requiredConfirmation = requiredConfirmation,
            createdAtMs = now,
            expiresAtMs = now + ttlMs.coerceAtLeast(1_000L)
        )
        active = ctx
        ctx
    }

    fun recordStep(
        stepLabel: String,
        currentAction: String = "",
        targetApp: String? = null,
        targetIdentity: String? = null,
        verifiedScreen: String? = null,
        requiredConfirmation: Boolean? = null
    ): TaskContext? = synchronized(lock) {
        clearExpiredLocked()
        val cur = active ?: return null
        val cleanStep = ActionCursorSanitizer.cleanDescription(stepLabel).take(60)
        val nextCompleted = (cur.completedSteps + cleanStep).takeLast(MAX_STEPS)
        val nextRemaining = cur.remainingSteps.filterNot { it.equals(cleanStep, ignoreCase = true) }
        val updated = cur.copy(
            targetApp = targetApp?.let { ActionCursorSanitizer.cleanDescription(it).take(60) } ?: cur.targetApp,
            targetIdentity = targetIdentity?.let { ActionCursorSanitizer.cleanDescription(it).take(60) } ?: cur.targetIdentity,
            currentAction = if (currentAction.isNotBlank()) ActionCursorSanitizer.cleanDescription(currentAction).take(60) else cur.currentAction,
            completedSteps = nextCompleted,
            remainingSteps = nextRemaining,
            lastVerifiedScreen = verifiedScreen?.take(80) ?: cur.lastVerifiedScreen,
            requiredConfirmation = requiredConfirmation ?: cur.requiredConfirmation,
            expiresAtMs = clockMs() + defaultTtlMs
        )
        active = updated
        updated
    }

    fun updateScreen(screenContext: ScreenIntelligenceEngine.ScreenContext): TaskContext? = synchronized(lock) {
        clearExpiredLocked()
        val cur = active ?: return null
        val summary = "${screenContext.foregroundApp}:${screenContext.currentScreen.name}" +
            (if (screenContext.pipOverlayDetected) "+PIP" else "")
        val updated = cur.copy(
            lastVerifiedScreen = summary.take(80),
            expiresAtMs = clockMs() + defaultTtlMs
        )
        active = updated
        updated
    }

    fun markAwaitingConfirmation(required: Boolean): TaskContext? = synchronized(lock) {
        clearExpiredLocked()
        val cur = active ?: return null
        val updated = cur.copy(requiredConfirmation = required)
        active = updated
        updated
    }

    fun current(): TaskContext? = synchronized(lock) {
        clearExpiredLocked()
        active
    }

    fun clearExpired(): Boolean = synchronized(lock) {
        clearExpiredLocked()
    }

    private fun clearExpiredLocked(): Boolean {
        val cur = active ?: return false
        if (clockMs() >= cur.expiresAtMs) {
            active = null
            return true
        }
        return false
    }

    fun clear() = synchronized(lock) {
        active = null
    }

    fun summaryForPrompt(): String = synchronized(lock) {
        clearExpiredLocked()
        val cur = active ?: return ""
        buildString {
            if (cur.targetApp.isNotBlank()) append("app=${cur.targetApp}")
            if (cur.targetIdentity.isNotBlank()) {
                if (isNotEmpty()) append(", ")
                append("target=${cur.targetIdentity}")
            }
            if (cur.currentAction.isNotBlank()) {
                if (isNotEmpty()) append(", ")
                append("action=${cur.currentAction}")
            }
            if (cur.lastVerifiedScreen.isNotBlank()) {
                if (isNotEmpty()) append(", ")
                append("screen=${cur.lastVerifiedScreen}")
            }
            if (cur.completedSteps.isNotEmpty()) {
                if (isNotEmpty()) append(", ")
                append("steps=${cur.completedSteps.size}")
            }
        }
    }

    companion object {
        const val DEFAULT_TTL_MS: Long = 180_000L // 3 minutes
        private const val MAX_STEPS = 12
    }
}
