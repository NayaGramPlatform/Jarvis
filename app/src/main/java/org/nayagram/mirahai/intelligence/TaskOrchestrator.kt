package org.nayagram.mirahai.intelligence

import org.nayagram.mirahai.cursor.ActionCursorSanitizer
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.BrandTypography
import java.util.Locale

/**
 * Pure-JVM multi-step Task Orchestrator & State Machine for Mirah AI (Phase 12).
 *
 * Shared equally across all three personas (Mirah AI, Maya AI, Azir AI).
 * Tracks the full task lifecycle, prevents duplicate consequential executions,
 * supports recovery after app switches or scrolling, prevents unrequested
 * scroll loops on YouTube watch pages, and provides volatile-safe target
 * revalidation so playing video timestamps never trigger false stale_screen errors.
 */
class TaskOrchestrator(
    private val defaultTtlMs: Long = DEFAULT_TTL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    enum class TaskState {
        IDLE,
        UNDERSTANDING,
        OBSERVING,
        TARGET_RESOLUTION,
        PLANNING,
        EXECUTING,
        VERIFYING,
        WAITING_FOR_PERMISSION,
        WAITING_FOR_CONFIRMATION,
        RETRYING,
        PAUSED,
        COMPLETED,
        FAILED,
        CANCELLED
    }

    enum class IntentKind {
        PLAY_SCREEN_VIDEO,
        COMMENT_ON_CURRENT_VIDEO,
        SEND_MESSAGE,
        SCROLL_AND_FIND,
        OPEN_APP,
        GENERIC_MULTI_STEP
    }

    data class PlannedStep(
        val id: String,
        val action: String,
        val description: String,
        val consequential: Boolean = false,
        val completed: Boolean = false,
        val verified: Boolean = false
    )

    data class OrchestratedTask(
        val taskId: String,
        val personaName: String,
        val originalRequest: String,
        val intent: IntentKind,
        val targetApp: String,
        val targetIdentity: String,
        val state: TaskState,
        val steps: List<PlannedStep>,
        val lastScreenSignature: String,
        val scrollCount: Int,
        val statusMessage: String,
        val stateHistory: List<TaskState>,
        val createdAtMs: Long,
        val expiresAtMs: Long
    )

    data class TargetMatchResult(
        val index: Int,
        val label: String,
        val reboundFromIndex: Int,
        val movedPx: Int
    )

    private val lock = Any()
    private var seq = 0L
    private var active: OrchestratedTask? = null
    private val executedFingerprints = LinkedHashSet<String>()

    fun current(): OrchestratedTask? = synchronized(lock) {
        clearExpiredLocked()
        active
    }

    fun startTask(
        request: String,
        persona: AssistantPersona = AssistantPersona.MIRAH,
        targetApp: String = "",
        targetIdentity: String = "",
        explicitIntent: IntentKind? = null
    ): OrchestratedTask = synchronized(lock) {
        seq += 1L
        executedFingerprints.clear()
        val now = clockMs()
        val cleanReq = ActionCursorSanitizer.cleanDescription(request).take(120)
        val intent = explicitIntent ?: classifyIntent(cleanReq)
        val steps = buildPlan(intent, targetApp, targetIdentity)
        val task = OrchestratedTask(
            taskId = "task_$seq",
            personaName = BrandTypography.formatDisplayName(persona.displayName),
            originalRequest = cleanReq,
            intent = intent,
            targetApp = ActionCursorSanitizer.cleanDescription(targetApp).take(60),
            targetIdentity = ActionCursorSanitizer.cleanDescription(targetIdentity).take(60),
            state = TaskState.UNDERSTANDING,
            steps = steps,
            lastScreenSignature = "",
            scrollCount = 0,
            statusMessage = "Understanding user intent.",
            stateHistory = listOf(TaskState.IDLE, TaskState.UNDERSTANDING),
            createdAtMs = now,
            expiresAtMs = now + defaultTtlMs
        )
        active = task
        task
    }

    fun transitionTo(next: TaskState, message: String = ""): OrchestratedTask? = synchronized(lock) {
        clearExpiredLocked()
        val cur = active ?: return null
        if (cur.state == TaskState.CANCELLED && next != TaskState.IDLE) return cur
        if (cur.state == TaskState.COMPLETED && next != TaskState.IDLE) return cur
        if (!isTransitionAllowed(cur.state, next)) return cur
        val updated = cur.copy(
            state = next,
            statusMessage = message.ifBlank { cur.statusMessage },
            stateHistory = (cur.stateHistory + next).takeLast(MAX_HISTORY),
            expiresAtMs = clockMs() + defaultTtlMs
        )
        active = updated
        updated
    }

    fun recordObservation(
        context: ScreenIntelligenceEngine.ScreenContext,
        signature: String
    ): OrchestratedTask? = synchronized(lock) {
        clearExpiredLocked()
        val cur = active ?: return null
        if (cur.state in TERMINAL_STATES) return cur

        val updatedSteps = cur.steps.map { step ->
            when {
                step.id == "open_app" && cur.targetApp.isNotBlank() &&
                    context.foregroundApp.contains(cur.targetApp, ignoreCase = true) ->
                    step.copy(completed = true, verified = true)
                step.id == "open_app" && cur.intent == IntentKind.SEND_MESSAGE &&
                    ScreenIntelligenceEngine.isMessagingApp(context.packageName, context.foregroundApp) ->
                    step.copy(completed = true, verified = true)
                step.id == "verify_playback" &&
                    context.playbackState == ScreenIntelligenceEngine.PlaybackState.PLAYING ->
                    step.copy(completed = true, verified = true)
                step.id == "open_comments" &&
                    context.currentScreen == ScreenIntelligenceEngine.ScreenType.COMMENT_PANEL ->
                    step.copy(completed = true, verified = true)
                step.id == "open_chat" && cur.targetIdentity.isNotBlank() &&
                    context.currentScreen == ScreenIntelligenceEngine.ScreenType.CHAT_THREAD &&
                    ScreenIntelligenceEngine.resolveVisibleRecipient(context, cur.targetIdentity).status ==
                        ScreenIntelligenceEngine.ResolutionStatus.RESOLVED ->
                    step.copy(completed = true, verified = true)
                else -> step
            }
        }

        val updated = cur.copy(
            steps = updatedSteps,
            lastScreenSignature = signature,
            state = if (cur.state in setOf(TaskState.UNDERSTANDING, TaskState.RETRYING, TaskState.PAUSED)) {
                TaskState.OBSERVING
            } else {
                cur.state
            },
            stateHistory = if (cur.state in setOf(TaskState.UNDERSTANDING, TaskState.RETRYING, TaskState.PAUSED)) {
                (cur.stateHistory + TaskState.OBSERVING).takeLast(MAX_HISTORY)
            } else {
                cur.stateHistory
            },
            expiresAtMs = clockMs() + defaultTtlMs
        )
        active = updated
        updated
    }

    /** Prevents duplicate execution of consequential actions within the same task. */
    fun canExecuteAction(fingerprint: String, consequential: Boolean): Boolean = synchronized(lock) {
        clearExpiredLocked()
        val cur = active ?: return true
        if (cur.state == TaskState.CANCELLED) return false
        if (consequential && fingerprint in executedFingerprints) return false
        true
    }

    fun markActionExecuted(fingerprint: String, consequential: Boolean) = synchronized(lock) {
        if (consequential && fingerprint.isNotBlank()) {
            executedFingerprints.add(fingerprint)
        }
    }

    fun markStepVerified(stepId: String, message: String = ""): OrchestratedTask? = synchronized(lock) {
        clearExpiredLocked()
        val cur = active ?: return null
        val updatedSteps = cur.steps.map {
            if (it.id == stepId) it.copy(completed = true, verified = true) else it
        }
        val allDone = updatedSteps.isNotEmpty() && updatedSteps.all { it.verified }
        val nextState = if (allDone) TaskState.COMPLETED else TaskState.VERIFYING
        val updated = cur.copy(
            steps = updatedSteps,
            state = if (cur.state == TaskState.CANCELLED) TaskState.CANCELLED else nextState,
            statusMessage = message.ifBlank { if (allDone) "All steps verified." else "Step verified." },
            stateHistory = (cur.stateHistory + nextState).takeLast(MAX_HISTORY),
            expiresAtMs = clockMs() + defaultTtlMs
        )
        active = updated
        updated
    }

    fun recordScroll(): Int = synchronized(lock) {
        val cur = active ?: return 0
        val next = cur.scrollCount + 1
        active = cur.copy(scrollCount = next, expiresAtMs = clockMs() + defaultTtlMs)
        next
    }

    /**
     * Generates a concrete, screen-aware hint to keep the model on track
     * (fixes unrequested YouTube scroll loops & premature phonebook fallbacks).
     */
    fun buildGuidanceHint(context: ScreenIntelligenceEngine.ScreenContext?): String = synchronized(lock) {
        if (context == null) {
            return "Screen observation unavailable — report honestly and do not guess UI elements."
        }
        val cur = active

        // YouTube watch page / comment panel direct guidance (fixes VID_20261230_110806!).
        if (ScreenIntelligenceEngine.isVideoApp(context.packageName, context.foregroundApp)) {
            if (context.currentScreen == ScreenIntelligenceEngine.ScreenType.COMMENT_PANEL) {
                val inputEl = context.visibleElements.firstOrNull { el ->
                    el.isEditable
                } ?: context.visibleElements.firstOrNull { el ->
                    el.isClickable && (el.label.lowercase(Locale.US).contains("comment") || el.label.contains("মন্তব্য"))
                }
                if (inputEl != null) {
                    return "COMMENT_PANEL is OPEN and comment input is visible at [${inputEl.index}] '${inputEl.label}'. Tap/type directly — DO NOT scroll!"
                }
            }
            if (context.currentScreen == ScreenIntelligenceEngine.ScreenType.VIDEO_PLAYER) {
                val commentsBtn = context.visibleElements.firstOrNull { el ->
                    val l = el.label.lowercase(Locale.US)
                    el.isClickable && (l == "comments" || l.startsWith("comments ") || l.contains("মন্তব্য"))
                }
                if (commentsBtn != null && cur?.intent == IntentKind.COMMENT_ON_CURRENT_VIDEO) {
                    return "Comments button is visible at [${commentsBtn.index}] '${commentsBtn.label}'. Tap it directly — DO NOT scroll!"
                }
                if (cur?.intent == IntentKind.COMMENT_ON_CURRENT_VIDEO && cur.scrollCount >= 1) {
                    return "Stop scrolling down related videos. Look for the Comments button near the player or scroll slightly UP once with amount='step'."
                }
            }
        }

        if (ScreenIntelligenceEngine.isMessagingApp(context.packageName, context.foregroundApp)) {
            if (context.visibleChatRows.isNotEmpty() && !cur?.targetIdentity.isNullOrBlank()) {
                val res = ScreenIntelligenceEngine.resolveVisibleRecipient(context, cur!!.targetIdentity)
                if (res.status == ScreenIntelligenceEngine.ResolutionStatus.RESOLVED && res.candidate != null) {
                    return "Visible chat row [${res.candidate.index}] '${res.candidate.displayName}' matches '${cur.targetIdentity}'. Tap it directly!"
                }
                if (res.status == ScreenIntelligenceEngine.ResolutionStatus.AMBIGUOUS) {
                    val names = res.alternatives.joinToString(", ") { it.displayName }
                    return "Ambiguous recipient: $names. Ask one concise clarifying question."
                }
            }
        }

        if (cur != null && cur.intent == IntentKind.PLAY_SCREEN_VIDEO &&
            context.playbackState == ScreenIntelligenceEngine.PlaybackState.PLAYING
        ) {
            return "The video is already playing."
        }
        return ""
    }

    /**
     * Re-evaluates the current screen after an interruption or app switch so
     * completed steps are NOT repeated and safe resumption can proceed.
     */
    fun recoverFromInterruption(context: ScreenIntelligenceEngine.ScreenContext, signature: String): String = synchronized(lock) {
        clearExpiredLocked()
        val cur = active ?: return "No active task to recover."
        if (cur.state == TaskState.CANCELLED) return "Task was cancelled by the user."
        recordObservation(context, signature)
        val refreshed = active ?: return "Task expired."
        val nextPending = refreshed.steps.firstOrNull { !it.verified }
            ?: return "All steps appear already verified."
        val transitioned = refreshed.copy(
            state = TaskState.TARGET_RESOLUTION,
            statusMessage = "Recovered on ${context.foregroundApp}; next step: ${nextPending.description}",
            stateHistory = (refreshed.stateHistory + TaskState.TARGET_RESOLUTION).takeLast(MAX_HISTORY)
        )
        active = transitioned
        return "Recovered task '${transitioned.originalRequest}' on ${context.foregroundApp}. Next unverified step: ${nextPending.description}."
    }

    fun cancel(reason: String = "Cancelled by user."): OrchestratedTask? = synchronized(lock) {
        val cur = active ?: return null
        val updated = cur.copy(
            state = TaskState.CANCELLED,
            statusMessage = reason,
            stateHistory = (cur.stateHistory + TaskState.CANCELLED).takeLast(MAX_HISTORY)
        )
        active = updated
        updated
    }

    fun clear() = synchronized(lock) {
        active = null
        executedFingerprints.clear()
    }

    private fun clearExpiredLocked() {
        val cur = active ?: return
        if (clockMs() >= cur.expiresAtMs && cur.state !in TERMINAL_STATES) {
            active = null
            executedFingerprints.clear()
        }
    }

    companion object {
        const val DEFAULT_TTL_MS: Long = 180_000L
        private const val MAX_HISTORY = 24
        private val TERMINAL_STATES = setOf(TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELLED)

        private val VOLATILE_TIME_REGEX = Regex("""\b\d{1,2}:\d{2}(:\d{2})?\b""")
        private val VOLATILE_DURATION_REGEX = Regex("""\b\d+\s+(second|seconds|minute|minutes|hour|hours)\b""", RegexOption.IGNORE_CASE)
        private val VOLATILE_VIEWS_REGEX = Regex("""\b\d+(\.\d+)?[KMB]?\s+(views?|watching)\b""", RegexOption.IGNORE_CASE)

        /**
         * Strips rapidly ticking video playback timers (e.g. "39:44", "39:45",
         * "1:02:46", "14 seconds") before hashing screen signatures so live
         * YouTube video playback does not cause endless false stale_screen errors.
         */
        fun normalizeVolatileLabel(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            return trimmed
                .replace(VOLATILE_TIME_REGEX, "<time>")
                .replace(VOLATILE_DURATION_REGEX, "<dur>")
                .replace(VOLATILE_VIEWS_REGEX, "<count>")
        }

        /**
         * Verifies whether a previously inspected target element is still uniquely
         * valid on a refreshed screen (even if a live video player ticker changed
         * the full-screen SHA-256 signature in the background).
         */
        fun rebindTargetIfStable(
            prevRole: String,
            prevLabel: String,
            prevCenterY: Int,
            prevEditable: Boolean,
            prevPassword: Boolean,
            currentElements: List<ScreenIntelligenceEngine.ScreenElementSummary>,
            maxDriftPx: Int = 72
        ): TargetMatchResult? {
            val cleanPrev = prevLabel.trim()
            val candidates = currentElements.filter { el ->
                el.role == prevRole &&
                    el.isEditable == prevEditable &&
                    el.isEnabled &&
                    el.label.trim().equals(cleanPrev, ignoreCase = true)
            }
            if (candidates.isEmpty()) return null
            // Avoid guessing between identical duplicate controls unless one sits right at the old spot.
            val scored = candidates.map { el ->
                val cy = (el.topPx + el.bottomPx) / 2
                el to kotlin.math.abs(cy - prevCenterY)
            }.sortedBy { it.second }

            val best = scored.first()
            if (best.second > maxDriftPx) return null
            if (scored.size > 1 && scored[1].second <= maxDriftPx && prevLabel.isNotBlank()) {
                return null
            }
            // Reject password fields defensively.
            if (prevPassword) return null

            return TargetMatchResult(
                index = best.first.index,
                label = best.first.label,
                reboundFromIndex = -1,
                movedPx = best.second
            )
        }

        fun classifyIntent(request: String): IntentKind {
            val lower = request.trim().lowercase(Locale.US)
            return when {
                lower.contains("comment") || lower.contains("কমেন্ট") || lower.contains("মন্তব্য") ->
                    IntentKind.COMMENT_ON_CURRENT_VIDEO
                lower.contains("message") || lower.contains("মেসেজ") || lower.contains("বার্তা") ||
                    lower.contains("sms") || lower.contains("পাঠাও") || lower.contains("লিখে দাও") ->
                    IntentKind.SEND_MESSAGE
                lower.contains("play") || lower.contains("প্লে") || lower.contains("চালাও") || lower.contains("চালু") ->
                    IntentKind.PLAY_SCREEN_VIDEO
                lower.contains("scroll") || lower.contains("স্ক্রল") || lower.contains("খুঁজ") ->
                    IntentKind.SCROLL_AND_FIND
                lower.startsWith("open ") || lower.contains("খোলো") || lower.contains("যাও") ->
                    IntentKind.OPEN_APP
                else -> IntentKind.GENERIC_MULTI_STEP
            }
        }

        fun buildPlan(intent: IntentKind, targetApp: String, targetIdentity: String): List<PlannedStep> = when (intent) {
            IntentKind.PLAY_SCREEN_VIDEO -> listOf(
                PlannedStep("observe", "inspect_screen", "Observe current screen"),
                PlannedStep("resolve_video", "resolve_video", "Identify intended video"),
                PlannedStep("play_action", "tap", "Play or resume video", consequential = false),
                PlannedStep("verify_playback", "inspect_screen", "Verify video playback state")
            )
            IntentKind.COMMENT_ON_CURRENT_VIDEO -> listOf(
                PlannedStep("observe", "inspect_screen", "Observe current video screen"),
                PlannedStep("open_comments", "tap", "Open comments panel"),
                PlannedStep("type_comment", "type_text", "Enter comment text", consequential = false),
                PlannedStep("submit_comment", "tap", "Submit comment", consequential = true),
                PlannedStep("verify_comment", "inspect_screen", "Verify comment outcome")
            )
            IntentKind.SEND_MESSAGE -> listOf(
                PlannedStep("open_app", "open_app", "Open ${targetApp.ifBlank { "messaging app" }}"),
                PlannedStep("resolve_contact", "inspect_screen", "Resolve recipient '${targetIdentity.ifBlank { "target" }}'"),
                PlannedStep("open_chat", "tap", "Open target conversation"),
                PlannedStep("compose", "type_text", "Prepare exact message"),
                PlannedStep("send_message", "tap", "Send message", consequential = true),
                PlannedStep("verify_sent", "inspect_screen", "Verify message delivery status")
            )
            IntentKind.SCROLL_AND_FIND -> listOf(
                PlannedStep("scroll", "scroll", "Scroll safely and refresh context"),
                PlannedStep("reobserve", "inspect_screen", "Re-identify visible target")
            )
            IntentKind.OPEN_APP -> listOf(
                PlannedStep("open_app", "open_app", "Open ${targetApp.ifBlank { "requested app" }}"),
                PlannedStep("verify_app", "inspect_screen", "Verify foreground app")
            )
            IntentKind.GENERIC_MULTI_STEP -> listOf(
                PlannedStep("observe", "inspect_screen", "Observe current screen"),
                PlannedStep("execute", "execute", "Execute requested action"),
                PlannedStep("verify", "inspect_screen", "Verify result")
            )
        }

        private fun isTransitionAllowed(from: TaskState, to: TaskState): Boolean {
            if (to == TaskState.CANCELLED || to == TaskState.FAILED || to == TaskState.PAUSED) return true
            if (from == to) return true
            return when (from) {
                TaskState.IDLE -> to == TaskState.UNDERSTANDING
                TaskState.UNDERSTANDING -> to in setOf(TaskState.OBSERVING, TaskState.PLANNING, TaskState.WAITING_FOR_PERMISSION)
                TaskState.OBSERVING -> to in setOf(
                    TaskState.TARGET_RESOLUTION, TaskState.PLANNING, TaskState.EXECUTING,
                    TaskState.WAITING_FOR_PERMISSION, TaskState.WAITING_FOR_CONFIRMATION, TaskState.COMPLETED
                )
                TaskState.TARGET_RESOLUTION -> to in setOf(
                    TaskState.PLANNING, TaskState.EXECUTING, TaskState.OBSERVING,
                    TaskState.WAITING_FOR_CONFIRMATION, TaskState.COMPLETED
                )
                TaskState.PLANNING -> to in setOf(
                    TaskState.EXECUTING, TaskState.OBSERVING, TaskState.WAITING_FOR_CONFIRMATION,
                    TaskState.WAITING_FOR_PERMISSION
                )
                TaskState.EXECUTING -> to in setOf(
                    TaskState.VERIFYING, TaskState.RETRYING, TaskState.OBSERVING,
                    TaskState.WAITING_FOR_CONFIRMATION, TaskState.COMPLETED
                )
                TaskState.VERIFYING -> to in setOf(
                    TaskState.COMPLETED, TaskState.OBSERVING, TaskState.TARGET_RESOLUTION,
                    TaskState.EXECUTING, TaskState.RETRYING, TaskState.WAITING_FOR_CONFIRMATION
                )
                TaskState.RETRYING -> to in setOf(TaskState.OBSERVING, TaskState.TARGET_RESOLUTION, TaskState.EXECUTING)
                TaskState.WAITING_FOR_PERMISSION -> to in setOf(TaskState.OBSERVING, TaskState.EXECUTING, TaskState.PLANNING)
                TaskState.WAITING_FOR_CONFIRMATION -> to in setOf(TaskState.EXECUTING, TaskState.VERIFYING, TaskState.OBSERVING)
                TaskState.PAUSED -> to in setOf(TaskState.OBSERVING, TaskState.TARGET_RESOLUTION, TaskState.EXECUTING)
                TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELLED -> to == TaskState.IDLE
            }
        }
    }
}
