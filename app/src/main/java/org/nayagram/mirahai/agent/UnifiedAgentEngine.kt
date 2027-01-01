package org.nayagram.mirahai.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.nayagram.mirahai.cursor.ActionCursorSanitizer
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.BrandTypography
import java.util.Locale

/**
 * Unified Multimodal AI Agent Engine (Phase 15).
 *
 * Single pure-JVM coordinator shared identically by Mirah AI, Maya AI (JARIF),
 * and Azir AI. Connects:
 * - Voice Session Manager
 * - Screen Intelligence Engine
 * - Camera Vision Engine
 * - Cursor Control Engine
 * - Integrated AI Browser
 * - Task Orchestration Engine
 * - Action Registry & Permission/Confirmation Gate
 * - Transparent Real-Time Activity Timeline
 *
 * Core guarantees:
 * - Lifecycle: UNDERSTAND -> OBSERVE -> PLAN -> VALIDATE -> EXECUTE -> VERIFY -> REPORT
 * - Cross-modal freshness: never mixes stale camera frames, old browser tabs,
 *   or outdated screen observations into a new task.
 * - Safe concurrency: duplicate command suppression, manual takeover pause,
 *   explicit resume requiring context refresh, immediate cancellation, and
 *   seamless persona switching during idle OR active tasks.
 */
class UnifiedAgentEngine(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val screenTtlMs: Long = DEFAULT_SCREEN_TTL_MS,
    private val browserTtlMs: Long = DEFAULT_BROWSER_TTL_MS,
    private val cameraTtlMs: Long = DEFAULT_CAMERA_TTL_MS,
    private val duplicateCommandWindowMs: Long = DEFAULT_DUP_WINDOW_MS
) {
    enum class Modality {
        VOICE,
        CHAT,
        SCREEN,
        BROWSER,
        CAMERA,
        HAND_TRACKING
    }

    enum class LifecycleStage(val activityLabel: String) {
        IDLE("Ready"),
        UNDERSTAND("Understanding request"),
        OBSERVE("Observing screen"),
        PLAN("Resolving target"),
        VALIDATE("Validating safety"),
        EXECUTE("Executing action"),
        VERIFY("Verifying result"),
        WAITING_PERMISSION("Waiting for permission"),
        WAITING_CONFIRMATION("Waiting for confirmation"),
        PAUSED_USER_CONTROL("Paused — you have control"),
        NETWORK_INTERRUPTED("Waiting for network"),
        COMPLETED("Completed"),
        FAILED("Failed"),
        CANCELLED("Cancelled")
    }

    data class ScreenObservation(
        val foregroundApp: String,
        val screenSignature: String,
        val screenSummary: String,
        val rotation: Int = 0,
        val capturedAtMs: Long
    )

    data class BrowserObservation(
        val tabId: String,
        val url: String,
        val title: String,
        val scopeNote: String,
        val isLoaded: Boolean,
        val capturedAtMs: Long
    )

    data class CameraObservation(
        val question: String,
        val summary: String,
        val lensLabel: String,
        val capturedAtMs: Long
    )

    data class UnifiedTaskSnapshot(
        val taskId: String = "",
        val persona: AssistantPersona = AssistantPersona.MIRAH,
        val activeModality: Modality = Modality.VOICE,
        val stage: LifecycleStage = LifecycleStage.IDLE,
        val requestSummary: String = "",
        val statusMessage: String = "Ready",
        val requiresContextRefresh: Boolean = false,
        val networkAvailable: Boolean = true,
        val appInForeground: Boolean = true,
        val retryCount: Int = 0,
        val maxRetries: Int = DEFAULT_MAX_RETRIES,
        val lastScreen: ScreenObservation? = null,
        val lastBrowser: BrowserObservation? = null,
        val lastCamera: CameraObservation? = null,
        val stageHistory: List<LifecycleStage> = emptyList(),
        val updatedAtMs: Long = 0L
    )

    sealed interface ActionGateDecision {
        data object Allowed : ActionGateDecision
        data class Blocked(val reason: String, val stage: LifecycleStage) : ActionGateDecision
    }

    private val lock = Any()
    private var taskSeq = 0L
    private var lastCommandSig = ""
    private var lastCommandAtMs = 0L

    private val _state = MutableStateFlow(UnifiedTaskSnapshot(updatedAtMs = clockMs()))
    val stateFlow: StateFlow<UnifiedTaskSnapshot> = _state.asStateFlow()

    /** Starts or updates a task while rejecting rapid duplicate identical commands. */
    fun beginTask(
        request: String,
        modality: Modality,
        persona: AssistantPersona,
        allowDuplicate: Boolean = false
    ): ActionGateDecision = synchronized(lock) {
        val now = clockMs()
        val cleanReq = ActionCursorSanitizer.cleanDescription(request).take(120)
        val cmdSig = "${modality.name}:${cleanReq.lowercase(Locale.US)}"
        if (!allowDuplicate && cleanReq.isNotBlank() && cmdSig == lastCommandSig &&
            (now - lastCommandAtMs) < duplicateCommandWindowMs
        ) {
            return@synchronized ActionGateDecision.Blocked(
                reason = "Duplicate command ignored — already processing this request.",
                stage = _state.value.stage
            )
        }
        lastCommandSig = cmdSig
        lastCommandAtMs = now
        taskSeq += 1L

        val cur = _state.value
        if (!cur.networkAvailable && modality in setOf(Modality.VOICE, Modality.CHAT, Modality.CAMERA)) {
            _state.value = cur.copy(
                taskId = "utask_$taskSeq",
                persona = persona,
                activeModality = modality,
                stage = LifecycleStage.NETWORK_INTERRUPTED,
                requestSummary = cleanReq,
                statusMessage = "Network unavailable — paused until connection returns",
                updatedAtMs = now
            )
            return@synchronized ActionGateDecision.Blocked(
                reason = "Network unavailable. Waiting for connection recovery.",
                stage = LifecycleStage.NETWORK_INTERRUPTED
            )
        }

        // Preserve fresh observations for the SAME modality only when valid; never leak stale data.
        val freshScreen = cur.lastScreen?.takeIf { isScreenFreshLocked(it, now) }
        val freshBrowser = cur.lastBrowser?.takeIf { isBrowserFreshLocked(it, now) }
        val freshCamera = cur.lastCamera?.takeIf { isCameraFreshLocked(it, now) }

        _state.value = cur.copy(
            taskId = "utask_$taskSeq",
            persona = persona,
            activeModality = modality,
            stage = LifecycleStage.UNDERSTAND,
            requestSummary = cleanReq,
            statusMessage = LifecycleStage.UNDERSTAND.activityLabel,
            requiresContextRefresh = false,
            retryCount = 0,
            lastScreen = freshScreen,
            lastBrowser = freshBrowser,
            lastCamera = freshCamera,
            stageHistory = listOf(LifecycleStage.UNDERSTAND),
            updatedAtMs = now
        )
        ActionGateDecision.Allowed
    }

    /**
     * Transitions the active task stage while protecting user-authoritative and
     * interrupted states. PAUSED_USER_CONTROL, CANCELLED, and NETWORK_INTERRUPTED
     * can only be exited via explicit beginTask(), resumeAfterRefresh(),
     * onNetworkChanged(true), or resetToIdle().
     */
    fun transitionStage(stage: LifecycleStage, message: String = "") = synchronized(lock) {
        val cur = _state.value
        if (cur.stage in LOCKED_STAGES && stage != cur.stage && stage !in TERMINAL_STAGES) {
            return@synchronized
        }
        if (cur.stage == LifecycleStage.CANCELLED && stage != LifecycleStage.CANCELLED) {
            return@synchronized
        }
        if (cur.stage == LifecycleStage.PAUSED_USER_CONTROL &&
            stage != LifecycleStage.PAUSED_USER_CONTROL &&
            stage != LifecycleStage.CANCELLED
        ) {
            return@synchronized
        }
        val safeMsg = ActionCursorSanitizer.cleanDescription(message).take(120)
            .ifBlank { stage.activityLabel }
        val nextHistory = (cur.stageHistory + stage).takeLast(MAX_HISTORY)
        _state.value = cur.copy(
            stage = stage,
            statusMessage = safeMsg,
            stageHistory = nextHistory,
            updatedAtMs = clockMs()
        )
    }

    fun recordScreenObservation(
        foregroundApp: String,
        screenSignature: String,
        screenSummary: String,
        rotation: Int = 0
    ) = synchronized(lock) {
        val cur = _state.value
        val obs = ScreenObservation(
            foregroundApp = ActionCursorSanitizer.cleanDescription(foregroundApp).take(60),
            screenSignature = screenSignature.trim().take(80),
            screenSummary = ActionCursorSanitizer.cleanDescription(screenSummary).take(120),
            rotation = rotation,
            capturedAtMs = clockMs()
        )
        _state.value = cur.copy(
            lastScreen = obs,
            requiresContextRefresh = false,
            updatedAtMs = obs.capturedAtMs
        )
    }

    fun recordBrowserObservation(
        tabId: String,
        url: String,
        title: String,
        scopeNote: String,
        isLoaded: Boolean
    ) = synchronized(lock) {
        val cur = _state.value
        val tabChanged = cur.lastBrowser != null && cur.lastBrowser.tabId != tabId
        val obs = BrowserObservation(
            tabId = tabId.trim(),
            url = url.trim().take(240),
            title = ActionCursorSanitizer.cleanDescription(title).take(80),
            scopeNote = ActionCursorSanitizer.cleanDescription(scopeNote).take(100),
            isLoaded = isLoaded,
            capturedAtMs = clockMs()
        )
        _state.value = cur.copy(
            lastBrowser = obs,
            activeModality = if (cur.activeModality == Modality.BROWSER || tabChanged) Modality.BROWSER else cur.activeModality,
            requiresContextRefresh = if (tabChanged) true else cur.requiresContextRefresh,
            statusMessage = if (tabChanged) "Browser tab switched — refreshing context" else cur.statusMessage,
            updatedAtMs = obs.capturedAtMs
        )
    }

    fun recordCameraObservation(question: String, summary: String, lensLabel: String) = synchronized(lock) {
        val cur = _state.value
        val obs = CameraObservation(
            question = ActionCursorSanitizer.cleanDescription(question).take(100),
            summary = ActionCursorSanitizer.cleanDescription(summary).take(180),
            lensLabel = lensLabel.trim().take(24),
            capturedAtMs = clockMs()
        )
        _state.value = cur.copy(
            activeModality = Modality.CAMERA,
            lastCamera = obs,
            updatedAtMs = obs.capturedAtMs
        )
    }

    fun invalidateCameraContext() = synchronized(lock) {
        _state.value = _state.value.copy(lastCamera = null, updatedAtMs = clockMs())
    }

    /**
     * Gate checked before executing any AI screen/browser action.
     * Enforces user-takeover pause, cancellation, network state, and context refresh.
     */
    fun validateExecution(modality: Modality, requiresFreshObservation: Boolean = false): ActionGateDecision =
        synchronized(lock) {
            val cur = _state.value
            val now = clockMs()
            when (cur.stage) {
                LifecycleStage.PAUSED_USER_CONTROL ->
                    return@synchronized ActionGateDecision.Blocked(
                        "Paused because user has manual control.",
                        LifecycleStage.PAUSED_USER_CONTROL
                    )
                LifecycleStage.CANCELLED ->
                    return@synchronized ActionGateDecision.Blocked(
                        "Task was cancelled by the user.",
                        LifecycleStage.CANCELLED
                    )
                LifecycleStage.WAITING_PERMISSION ->
                    return@synchronized ActionGateDecision.Blocked(
                        "Waiting for required permission.",
                        LifecycleStage.WAITING_PERMISSION
                    )
                LifecycleStage.WAITING_CONFIRMATION ->
                    return@synchronized ActionGateDecision.Blocked(
                        "Waiting for user confirmation.",
                        LifecycleStage.WAITING_CONFIRMATION
                    )
                else -> Unit
            }
            if (!cur.networkAvailable && modality in setOf(Modality.CAMERA, Modality.BROWSER, Modality.VOICE)) {
                return@synchronized ActionGateDecision.Blocked(
                    "Network unavailable for ${modality.name.lowercase(Locale.US)}.",
                    LifecycleStage.NETWORK_INTERRUPTED
                )
            }
            if (cur.requiresContextRefresh && requiresFreshObservation) {
                return@synchronized ActionGateDecision.Blocked(
                    "Context changed — refresh observation before acting.",
                    LifecycleStage.OBSERVE
                )
            }
            if (requiresFreshObservation && modality == Modality.SCREEN) {
                val obs = cur.lastScreen
                if (obs == null || !isScreenFreshLocked(obs, now)) {
                    return@synchronized ActionGateDecision.Blocked(
                        "Screen observation is missing or stale — inspect screen first.",
                        LifecycleStage.OBSERVE
                    )
                }
            }
            if (requiresFreshObservation && modality == Modality.BROWSER) {
                val obs = cur.lastBrowser
                if (obs == null || !isBrowserFreshLocked(obs, now)) {
                    return@synchronized ActionGateDecision.Blocked(
                        "Browser tab context is stale — refresh tab context first.",
                        LifecycleStage.OBSERVE
                    )
                }
            }
            ActionGateDecision.Allowed
        }

    fun onUserTakeover(reason: String = "User took manual control") = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            stage = LifecycleStage.PAUSED_USER_CONTROL,
            requiresContextRefresh = true,
            statusMessage = ActionCursorSanitizer.cleanDescription(reason).take(120),
            stageHistory = (cur.stageHistory + LifecycleStage.PAUSED_USER_CONTROL).takeLast(MAX_HISTORY),
            updatedAtMs = clockMs()
        )
    }

    /** Resumes AI control while forcing a fresh observation before any target click. */
    fun resumeAfterRefresh(reason: String = "AI resumed — refreshing context") = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            stage = LifecycleStage.OBSERVE,
            requiresContextRefresh = true,
            statusMessage = ActionCursorSanitizer.cleanDescription(reason).take(120),
            stageHistory = (cur.stageHistory + LifecycleStage.OBSERVE).takeLast(MAX_HISTORY),
            updatedAtMs = clockMs()
        )
    }

    fun cancelActiveTask(reason: String = "Cancelled by user") = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            stage = LifecycleStage.CANCELLED,
            requiresContextRefresh = true,
            statusMessage = ActionCursorSanitizer.cleanDescription(reason).take(120),
            stageHistory = (cur.stageHistory + LifecycleStage.CANCELLED).takeLast(MAX_HISTORY),
            updatedAtMs = clockMs()
        )
    }

    /** Safe bounded retry check. Returns true if another retry is permitted. */
    fun tryConsumeRetry(reason: String = "Retrying safely"): Boolean = synchronized(lock) {
        val cur = _state.value
        if (cur.stage in LOCKED_STAGES) {
            return@synchronized false
        }
        if (cur.retryCount >= cur.maxRetries) {
            _state.value = cur.copy(
                stage = LifecycleStage.FAILED,
                statusMessage = "Retry limit reached (${cur.maxRetries}). Stopped safely.",
                updatedAtMs = clockMs()
            )
            return@synchronized false
        }
        _state.value = cur.copy(
            retryCount = cur.retryCount + 1,
            stage = LifecycleStage.OBSERVE,
            requiresContextRefresh = true,
            statusMessage = "$reason (${cur.retryCount + 1}/${cur.maxRetries})",
            updatedAtMs = clockMs()
        )
        true
    }

    /** Handles persona switch cleanly during idle OR active tasks without dropping context. */
    fun onPersonaSwitched(newPersona: AssistantPersona) = synchronized(lock) {
        val cur = _state.value
        val display = BrandTypography.formatDisplayName(newPersona.displayName)
        _state.value = cur.copy(
            persona = newPersona,
            statusMessage = if (cur.taskId.isNotBlank() && cur.stage !in TERMINAL_STAGES) {
                "$display continuing active task"
            } else {
                "$display ready"
            },
            updatedAtMs = clockMs()
        )
    }

    fun onNetworkChanged(available: Boolean) = synchronized(lock) {
        val cur = _state.value
        if (available && cur.stage == LifecycleStage.NETWORK_INTERRUPTED) {
            // Force fresh observation after reconnect; never reuse stale screen/camera targets.
            _state.value = cur.copy(
                networkAvailable = true,
                stage = LifecycleStage.OBSERVE,
                requiresContextRefresh = true,
                lastScreen = null,
                lastCamera = null,
                statusMessage = "Connection restored — refreshing context",
                stageHistory = (cur.stageHistory + LifecycleStage.OBSERVE).takeLast(MAX_HISTORY),
                updatedAtMs = clockMs()
            )
        } else if (!available) {
            // Never overwrite user-authoritative pause, cancellation, waiting gates, or terminal states.
            val canPauseForNetwork = cur.stage !in PROTECTED_STAGES && cur.stage != LifecycleStage.IDLE
            val nextStage = if (canPauseForNetwork) LifecycleStage.NETWORK_INTERRUPTED else cur.stage
            val nextHistory = if (nextStage != cur.stage) {
                (cur.stageHistory + nextStage).takeLast(MAX_HISTORY)
            } else cur.stageHistory
            _state.value = cur.copy(
                networkAvailable = false,
                stage = nextStage,
                requiresContextRefresh = true,
                lastScreen = null,
                lastCamera = null,
                statusMessage = if (nextStage == LifecycleStage.NETWORK_INTERRUPTED && nextStage != cur.stage) {
                    "Network lost — paused safely"
                } else cur.statusMessage,
                stageHistory = nextHistory,
                updatedAtMs = clockMs()
            )
        } else {
            _state.value = cur.copy(networkAvailable = true, updatedAtMs = clockMs())
        }
    }

    fun onAppBackgrounded() = synchronized(lock) {
        val cur = _state.value
        // Camera & screen observations become stale once the user leaves the app.
        _state.value = cur.copy(
            appInForeground = false,
            requiresContextRefresh = true,
            lastCamera = null,
            updatedAtMs = clockMs()
        )
    }

    fun onAppForegrounded() = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            appInForeground = true,
            requiresContextRefresh = true,
            updatedAtMs = clockMs()
        )
    }

    fun resetToIdle() = synchronized(lock) {
        val cur = _state.value
        _state.value = cur.copy(
            taskId = "",
            stage = LifecycleStage.IDLE,
            requestSummary = "",
            statusMessage = "Ready",
            retryCount = 0,
            stageHistory = emptyList(),
            updatedAtMs = clockMs()
        )
    }

    /** Builds a concise, sanitized cross-modal snapshot safe for LLM system prompts. */
    fun buildPromptContext(): String = synchronized(lock) {
        val cur = _state.value
        val now = clockMs()
        val lines = mutableListOf<String>()
        lines.add("UNIFIED MULTIMODAL AGENT STATE")
        lines.add("- Active persona: ${BrandTypography.formatDisplayName(cur.persona.displayName)}")
        lines.add("- Active input source: ${cur.activeModality.name}")
        lines.add("- Lifecycle stage: ${cur.stage.activityLabel}")
        if (cur.requiresContextRefresh) {
            lines.add("- Context notice: Context changed — re-observe before clicking or assuming prior state.")
        }
        if (!cur.networkAvailable) {
            lines.add("- Network: unavailable (offline)")
        }
        cur.lastScreen?.takeIf { isScreenFreshLocked(it, now) }?.let { s ->
            lines.add("- Fresh screen: ${s.foregroundApp} — ${s.screenSummary}")
        }
        cur.lastBrowser?.takeIf { isBrowserFreshLocked(it, now) }?.let { b ->
            lines.add("- Fresh browser tab (${b.tabId}): ${b.title} (${b.url}) · ${b.scopeNote}")
        }
        cur.lastCamera?.takeIf { isCameraFreshLocked(it, now) }?.let { c ->
            lines.add("- Recent camera observation (${c.lensLabel}): ${c.summary}")
        }
        lines.joinToString("\n")
    }

    fun hasFreshScreen(): Boolean = synchronized(lock) {
        val s = _state.value.lastScreen ?: return false
        isScreenFreshLocked(s, clockMs())
    }

    fun hasFreshBrowser(): Boolean = synchronized(lock) {
        val b = _state.value.lastBrowser ?: return false
        isBrowserFreshLocked(b, clockMs())
    }

    fun hasFreshCamera(): Boolean = synchronized(lock) {
        val c = _state.value.lastCamera ?: return false
        isCameraFreshLocked(c, clockMs())
    }

    private fun isScreenFreshLocked(obs: ScreenObservation, now: Long): Boolean =
        (now - obs.capturedAtMs) in 0L..screenTtlMs

    private fun isBrowserFreshLocked(obs: BrowserObservation, now: Long): Boolean =
        (now - obs.capturedAtMs) in 0L..browserTtlMs

    private fun isCameraFreshLocked(obs: CameraObservation, now: Long): Boolean =
        (now - obs.capturedAtMs) in 0L..cameraTtlMs

    companion object {
        const val DEFAULT_SCREEN_TTL_MS = 30_000L
        const val DEFAULT_BROWSER_TTL_MS = 120_000L
        const val DEFAULT_CAMERA_TTL_MS = 60_000L
        const val DEFAULT_DUP_WINDOW_MS = 1_500L
        const val DEFAULT_MAX_RETRIES = 2
        private const val MAX_HISTORY = 24

        private val TERMINAL_STAGES = setOf(
            LifecycleStage.COMPLETED,
            LifecycleStage.FAILED,
            LifecycleStage.CANCELLED
        )

        private val LOCKED_STAGES = setOf(
            LifecycleStage.PAUSED_USER_CONTROL,
            LifecycleStage.CANCELLED,
            LifecycleStage.NETWORK_INTERRUPTED
        )

        private val PROTECTED_STAGES = TERMINAL_STAGES + setOf(
            LifecycleStage.PAUSED_USER_CONTROL,
            LifecycleStage.WAITING_PERMISSION,
            LifecycleStage.WAITING_CONFIRMATION
        )
    }
}
