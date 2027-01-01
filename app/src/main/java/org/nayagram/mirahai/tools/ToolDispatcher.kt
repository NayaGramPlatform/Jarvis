package org.nayagram.mirahai.tools

import android.content.Context
import com.google.gson.JsonObject
import org.nayagram.mirahai.agent.ActionIdempotencyClass
import org.nayagram.mirahai.agent.TaskExecutionStatus
import org.nayagram.mirahai.agent.ToolRiskClassifier
import org.nayagram.mirahai.agent.VerifiedActionResult
import org.nayagram.mirahai.data.JarvisConstants
import org.nayagram.mirahai.data.ActivityCategory
import org.nayagram.mirahai.cursor.ActionCursorEvent
import org.nayagram.mirahai.cursor.CursorState
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine
import org.nayagram.mirahai.intelligence.TaskContextManager
import org.nayagram.mirahai.intelligence.TaskOrchestrator
import org.nayagram.mirahai.data.ActivityStatus
import org.nayagram.mirahai.data.JarvisPreferences
import java.util.ArrayDeque
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Dispatches all 16 tools with fail-closed safety guards, trusted one-shot approval,
 * task-scoped duplicate prevention, 25-step budget, 8s timeout, cancellable in-flight
 * work, structured outcome verification, and a 50-entry in-memory audit log
 * (never logging typed text or keys).
 */
class ToolDispatcher(
    context: Context,
    private val prefs: JarvisPreferences,
    private val onVoiceSwitched: (String) -> Unit,
    private val trustedApprovalVerifier: ((toolName: String, args: Map<String, String>) -> Boolean)? = null,
    private val onActivityEvent: ((ActivityCategory, ActivityStatus, String, String) -> Unit)? = null,
    private val onOpenRecentActivity: () -> Unit = {},
    private val onActionExecuteCue: () -> Unit = {},
    private val onCursorEvent: ((ActionCursorEvent) -> Unit)? = null,
    private val onBrowserAction: ((action: String, value: String) -> String)? = null,
    private val cursorControlEngine: org.nayagram.mirahai.cursor.CursorControlEngine? = null,
    private val unifiedAgentEngine: org.nayagram.mirahai.agent.UnifiedAgentEngine? = null,
    private val isCameraVisionActive: () -> Boolean = { false },
    private val onTriggerCameraVision: ((String) -> Boolean)? = null
) {

    data class AuditEntry(
        val timestampMs: Long,
        val tool: String,
        val ok: Boolean,
        val status: String = if (ok) TaskExecutionStatus.SUCCESS.name else TaskExecutionStatus.FAILED.name,
    )

    private val screenInspector = ScreenInspector(context.applicationContext, onCursorEvent = onCursorEvent)
    private val directTools = DirectTools(
        context = context.applicationContext,
        foregroundPackageProvider = { screenInspector.captureCurrentPackage() },
    )
    private val executor = Executors.newSingleThreadExecutor()
    private val dedupLedger = ActionDeduplicationLedger()
    private val taskContextManager = TaskContextManager()
    private val taskOrchestrator = TaskOrchestrator()

    private val cancelled = AtomicBoolean(false)
    private val activeFuture = AtomicReference<Future<JsonObject>?>(null)
    private var stepsUsed = 0
    private var lastActionSignature = ""
    private var repeatCount = 0

    // Tracks task-level consequential outcomes so task_done never masks failures or uncertainty.
    private var totalConsequential = 0
    private var verifiedSucceeded = 0
    private var failedSteps = 0
    private var blockedSteps = 0
    private var needsUserInputSteps = 0
    private var unverifiedSteps = 0
    private var partialSteps = 0

    private val auditLog = ArrayDeque<AuditEntry>(MAX_AUDIT_ENTRIES)

    fun resetTaskState() {
        cancelled.set(false)
        stepsUsed = 0
        lastActionSignature = ""
        repeatCount = 0
        totalConsequential = 0
        verifiedSucceeded = 0
        failedSteps = 0
        blockedSteps = 0
        needsUserInputSteps = 0
        unverifiedSteps = 0
        partialSteps = 0
        dedupLedger.clear(rotateKey = true)
        directTools.resetTaskState()
        taskContextManager.clear()
        taskOrchestrator.clear()
    }

    fun cancel() {
        cancelled.set(true)
        taskOrchestrator.cancel("Cancelled by user.")
        // Best-effort interruption of the currently executing tool. Tools must
        // still validate cancellation around their own Android side effects.
        activeFuture.getAndSet(null)?.cancel(true)
    }

    /** Clears cancellation ONLY when the user explicitly resumes AI control. */
    fun clearCancellationForResume() {
        cancelled.set(false)
    }

    fun isPhoneTaskTool(name: String): Boolean {
        return name in setOf(
            "inspect_screen", "tap", "type_text", "scroll", "press_key", "wait",
            "open_app", "open_url", "search_web", "browser_action", "play_media",
            "open_settings", "lookup_contact", "prepare_message", "prepare_comment", "call_contact"
        )
    }

    @Synchronized
    fun dispatch(name: String, args: JsonObject): JsonObject {
        val argMap = args.entrySet().associate { (k, v) ->
            k to (if (v.isJsonNull) "" else runCatching { v.asString }.getOrDefault(v.toString()))
        }
        taskContextManager.clearExpired()
        val confirmRoutine = prefs.isConfirmRoutineActionsEnabled()
        val allowVoiceSend = prefs.isHandsFreeSendEnabled()
        val isConsequential = ToolRiskClassifier.requiresTrustedApproval(name)
        val requiresApproval = ToolRiskClassifier.requiresTrustedApproval(name, argMap, confirmRoutine, allowVoiceSend)
        when (val decision = ToolDispatchGuard.evaluate(name, argMap, cancelled.get(), trustedApprovalVerifier, confirmRoutine, allowVoiceSend)) {
            is ToolDispatchGuard.Decision.Denied -> {
                return recordAndReturn(name, fail(name, decision.error, decision.hint), trackOutcome = isConsequential)
            }
            ToolDispatchGuard.Decision.Allowed -> Unit
        }
        // Re-check cancellation after waiting on the user confirmation dialog.
        if (cancelled.get()) {
            return recordAndReturn(name, fail(name, "cancelled", "Stopped by user."), trackOutcome = isConsequential)
        }
        // Respect manual cursor takeover / stop for screen-mutating actions.
        val isScreenMutating = name in setOf("tap", "type_text", "scroll", "press_key")
        if (isScreenMutating) {
            val owner = cursorControlEngine?.stateFlow?.value?.owner
            if (owner == org.nayagram.mirahai.cursor.CursorControlEngine.ControlOwner.USER ||
                owner == org.nayagram.mirahai.cursor.CursorControlEngine.ControlOwner.PAUSED ||
                owner == org.nayagram.mirahai.cursor.CursorControlEngine.ControlOwner.STOPPED
            ) {
                return recordAndReturn(
                    name,
                    fail(name, "user_control_active", "Paused because you have manual control. Tap Resume to let AI continue."),
                    trackOutcome = isConsequential
                )
            }
            val gate = unifiedAgentEngine?.validateExecution(
                modality = org.nayagram.mirahai.agent.UnifiedAgentEngine.Modality.SCREEN,
                requiresFreshObservation = name in setOf("tap", "type_text")
            )
            if (gate is org.nayagram.mirahai.agent.UnifiedAgentEngine.ActionGateDecision.Blocked) {
                return recordAndReturn(
                    name,
                    fail(name, "context_refresh_required", gate.reason),
                    trackOutcome = isConsequential
                )
            }
        }

        if (name != "task_done" && stepsUsed >= MAX_STEPS) {
            return recordAndReturn(
                name,
                fail(name, "step_limit", "Reached the 25-step task budget. Tell the user where you stopped."),
                trackOutcome = isConsequential,
            )
        }

        val idempotencyClass = ResultVerifier.idempotencyFor(name, argMap)
        val dedupDigest = buildDedupDigest(name, argMap)
        val priorDuplicate = dedupLedger.shouldBlockDuplicate(idempotencyClass, dedupDigest)
        if (priorDuplicate != null) {
            return recordAndReturn(
                name,
                fail(
                    name,
                    "duplicate_blocked",
                    "Blocked duplicate '$name' after prior attempt (${priorDuplicate.status.name}). Verify the current state instead of retrying."
                ),
                trackOutcome = isConsequential,
            )
        }

        val actionSig = buildRepeatSignature(name, args)
        if (name != "wait" && name != "inspect_screen") {
            if (actionSig == lastActionSignature) {
                repeatCount++
                if (repeatCount >= 3) {
                    return recordAndReturn(
                        name,
                        fail(name, "stuck", "Repeated the same action 3 times. Try something else or ask the user."),
                        trackOutcome = isConsequential,
                    )
                }
            } else {
                lastActionSignature = actionSig
                repeatCount = 1
            }
        }

        if (name != "task_done") {
            stepsUsed++
        }

        val activePersonaLabel = org.nayagram.mirahai.data.BrandTypography.formatDisplayName(prefs.getPersona().displayName)
        val crossApp = name in setOf("open_app", "open_url", "play_media", "open_settings", "search_web")
        if (name != "wait") {
            onActivityEvent?.invoke(
                ActivityCategory.ACTION,
                ActivityStatus.STARTED,
                "$activePersonaLabel · ${formatToolTitle(name)}",
                "Running step $stepsUsed"
            )
            // Only emit pre-action cursor for real cross-app launches; ScreenInspector owns
            // exact pixel coordinates for tap/type_text/scroll (never emit fake center clicks!).
            if (crossApp) {
                onCursorEvent?.invoke(
                    ActionCursorEvent(
                        targetApp = argMap["app_name"].orEmpty().ifBlank { argMap["engine"].orEmpty() },
                        targetDescription = if (!argMap["app_name"].isNullOrBlank()) {
                            "Open · ${argMap["app_name"]}"
                        } else {
                            formatToolTitle(name)
                        },
                        actionType = name,
                        state = CursorState.EXECUTING,
                        normalizedX = 0.5f,
                        normalizedY = 0.48f,
                        isCrossAppTransition = true
                    )
                )
            }
        }
        if (name != "wait" && name != "inspect_screen" && name != "task_done") {
            onActionExecuteCue()
        }
        val executionStarted = AtomicBoolean(false)
        val future = executor.submit(Callable {
            executionStarted.set(true)
            executeTool(name, args, trustedApproved = requiresApproval, allowHandsFreeDraft = !confirmRoutine, allowVoiceSendTaps = allowVoiceSend && !confirmRoutine)
        })
        activeFuture.set(future)
        // Close the race where cancel() runs between the initial flag check and
        // publishing the future reference.
        if (cancelled.get()) {
            activeFuture.getAndSet(null)?.cancel(true)
        }

        val result = try {
            future.get(TOOL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            val started = executionStarted.get()
            ResultVerifier.classifyError(
                tool = name,
                errorCode = "timeout",
                hint = if (started) {
                    "Tool '$name' timed out after starting; do not retry blindly before checking the screen."
                } else {
                    "Tool '$name' timed out before starting."
                },
                actionDispatched = started,
            ).toToolJson()
        } catch (_: CancellationException) {
            fail(name, "cancelled", "Stopped by user.")
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            future.cancel(true)
            fail(name, "cancelled", "Stopped by user.")
        } catch (t: Throwable) {
            fail(name, "tool_error", t.message ?: "Tool execution failed.")
        } finally {
            activeFuture.compareAndSet(future, null)
        }

        val status = parseStatus(result)
        val dispatched = result.get("action_dispatched")?.asBoolean ?: executionStarted.get()
        if (idempotencyClass == ActionIdempotencyClass.NON_IDEMPOTENT && dispatched) {
            dedupLedger.record(dedupDigest, name, dispatched = true, status = status)
        }

        if (name in setOf("inspect_screen", "scroll", "tap", "type_text", "wait")) {
            screenInspector.currentScreenContext()?.let { ctx ->
                if (taskContextManager.current() == null) {
                    taskContextManager.startTask(
                        originalRequest = formatToolTitle(name),
                        targetApp = ctx.foregroundApp,
                        currentAction = name
                    )
                }
                taskContextManager.updateScreen(ctx)
                val obsSig = screenInspector.currentSnapshotSignature()
                cursorControlEngine?.updateObservation(ctx.foregroundApp, obsSig, rotation = 0)
                unifiedAgentEngine?.let { eng ->
                    val curStage = eng.stateFlow.value.stage
                    if (curStage in setOf(
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.IDLE,
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.COMPLETED,
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.FAILED
                        )
                    ) {
                        eng.beginTask(
                            request = formatToolTitle(name),
                            modality = org.nayagram.mirahai.agent.UnifiedAgentEngine.Modality.SCREEN,
                            persona = prefs.getPersona(),
                            allowDuplicate = true
                        )
                    }
                    eng.recordScreenObservation(
                        foregroundApp = ctx.foregroundApp,
                        screenSignature = obsSig,
                        screenSummary = ctx.currentScreen.name
                    )
                    val nextStage = when (name) {
                        "inspect_screen", "wait" -> org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.OBSERVE
                        "tap", "type_text", "scroll" -> org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.VERIFY
                        else -> null
                    }
                    if (nextStage != null && eng.stateFlow.value.stage !in setOf(
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.PAUSED_USER_CONTROL,
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.CANCELLED,
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.NETWORK_INTERRUPTED
                        )
                    ) {
                        eng.transitionStage(nextStage, formatToolTitle(name))
                    }
                }
                if (taskOrchestrator.current() == null) {
                    val inferredIntent = when {
                        ScreenIntelligenceEngine.isCommentContext(ctx) -> TaskOrchestrator.IntentKind.COMMENT_ON_CURRENT_VIDEO
                        ScreenIntelligenceEngine.isMessagingApp(ctx.packageName, ctx.foregroundApp) -> TaskOrchestrator.IntentKind.SEND_MESSAGE
                        ScreenIntelligenceEngine.isVideoApp(ctx.packageName, ctx.foregroundApp) -> TaskOrchestrator.IntentKind.PLAY_SCREEN_VIDEO
                        else -> TaskOrchestrator.IntentKind.GENERIC_MULTI_STEP
                    }
                    taskOrchestrator.startTask(
                        request = formatToolTitle(name),
                        persona = prefs.getPersona(),
                        targetApp = ctx.foregroundApp,
                        explicitIntent = inferredIntent
                    )
                }
                if (name == "scroll") {
                    taskOrchestrator.recordScroll()
                }
                taskOrchestrator.recordObservation(ctx, screenInspector.currentSnapshotSignature())
                taskOrchestrator.current()?.let { curTask ->
                    result.addProperty("task_state", curTask.state.name)
                    result.addProperty("task_intent", curTask.intent.name)
                }
                val hint = taskOrchestrator.buildGuidanceHint(ctx)
                if (hint.isNotBlank()) {
                    result.addProperty("orchestration_hint", hint)
                }
                val summary = taskContextManager.summaryForPrompt()
                if (summary.isNotBlank()) {
                    result.addProperty("task_context", summary)
                }
            }
        }
        return recordAndReturn(name, result, trackOutcome = name != "task_done" && isConsequential)
    }

    fun getAuditSnapshot(): List<AuditEntry> = synchronized(auditLog) { auditLog.toList() }

    private fun executeTool(
        name: String,
        args: JsonObject,
        trustedApproved: Boolean,
        allowHandsFreeDraft: Boolean = false,
        allowVoiceSendTaps: Boolean = false
    ): JsonObject {
        return when (name) {
            "inspect_screen" -> screenInspector.inspect()
            "tap" -> screenInspector.tap(
                number = args.int("number"),
                label = args.str("label"),
                mode = args.str("mode", "tap"),
                userConfirmed = trustedApproved, // True only after consumed OneShotApprovalGate UI decision.
                allowVoiceSendTaps = allowVoiceSendTaps
            )
            "type_text" -> screenInspector.typeText(
                number = args.int("number"),
                label = args.str("label"),
                text = args.str("text"),
                submit = args.bool("submit", false),
                clearFirst = args.bool("clear_first", false)
            )
            "scroll" -> screenInspector.scroll(
                direction = args.str("direction", "down"),
                amount = args.str("amount", "step")
            )
            "press_key" -> screenInspector.pressKey(args.str("key"))
            "wait" -> screenInspector.waitAndInspect(args.long("ms", 800L))

            "open_app" -> {
                val app = args.str("app_name")
                if (isCameraVisionActive() && org.nayagram.mirahai.vision.CameraVisionPolicy.isCameraAppName(app)) {
                    val triggered = onTriggerCameraVision?.invoke("") == true
                    return JsonObject().apply {
                        addProperty("ok", true)
                        addProperty("tool", "open_app")
                        addProperty("redirected", "camera_vision")
                        addProperty("capture_triggered", triggered)
                        addProperty(
                            "message",
                            if (triggered) {
                                "Built-in Camera Vision is already open — triggered a fresh snapshot analysis instead of leaving Mirah AI to open the system Camera app."
                            } else {
                                "Built-in Camera Vision is already open. Do not launch the system Camera app; ask the user to tap Ask or check the latest camera observation."
                            }
                        )
                    }
                }
                taskContextManager.startTask(
                    originalRequest = "Open $app",
                    targetApp = app,
                    currentAction = "open_app"
                )
                taskOrchestrator.startTask(
                    request = "Open $app",
                    persona = prefs.getPersona(),
                    targetApp = app,
                    explicitIntent = TaskOrchestrator.IntentKind.OPEN_APP
                )
                directTools.openApp(app)
            }
            "open_url" -> directTools.openUrl(args.str("url"))
            "play_media" -> directTools.playMedia(
                query = args.str("query"),
                mediaType = args.str("media_type", "any")
            )
            "media_control" -> directTools.mediaControl(args.str("action"))
            "open_settings" -> directTools.openSettings(args.str("section", "main"))
            "set_volume" -> directTools.setVolume(
                percent = if (args.has("percent") && !args.get("percent").isJsonNull) args.int("percent") else null,
                direction = if (args.has("direction") && !args.get("direction").isJsonNull) args.str("direction") else null
            )
            "set_flashlight" -> directTools.setFlashlight(args.bool("on", false))
            "set_alarm" -> directTools.setAlarm(
                hour = args.int("hour", -1),
                minute = args.int("minute", -1),
                label = args.str("label").ifBlank { null }
            )
            "set_timer" -> directTools.setTimer(
                seconds = args.int("seconds", -1),
                label = args.str("label").ifBlank { null }
            )
            "prepare_message" -> directTools.prepareMessage(
                recipient = args.str("recipient"),
                body = args.str("body"),
                channel = args.str("channel", "sms"),
                userConfirmed = trustedApproved, // True only after consumed OneShotApprovalGate UI decision.
                allowHandsFreeDraft = allowHandsFreeDraft
            )
            "lookup_contact" -> {
                val query = args.str("query")
                val res = directTools.lookupContact(query)
                val matchCount = res.get("match_count")?.takeIf { !it.isJsonNull }?.let { runCatching { it.asString.toIntOrNull() }.getOrNull() } ?: -1
                val curCtx = screenInspector.currentScreenContext()
                if (matchCount == 0 && curCtx != null && ScreenIntelligenceEngine.isMessagingApp(curCtx.packageName, curCtx.foregroundApp)) {
                    val onScreen = ScreenIntelligenceEngine.resolveVisibleRecipient(curCtx, query)
                    if (onScreen.status == ScreenIntelligenceEngine.ResolutionStatus.RESOLVED && onScreen.candidate != null) {
                        res.addProperty("on_screen_match_index", onScreen.candidate.index)
                        res.addProperty("on_screen_match_name", onScreen.candidate.displayName)
                        res.addProperty(
                            "verification_note",
                            "No phonebook contact matched '$query', BUT visible chat row [${onScreen.candidate.index}] '${onScreen.candidate.displayName}' IS ON SCREEN in ${curCtx.foregroundApp}. Tap that row instead of asking for a phone number!"
                        )
                    } else if (onScreen.status == ScreenIntelligenceEngine.ResolutionStatus.AMBIGUOUS) {
                        val names = onScreen.alternatives.joinToString(", ") { it.displayName }
                        res.addProperty(
                            "verification_note",
                            "Multiple matching chats are visible on screen ($names). Ask the user which one."
                        )
                    }
                }
                res
            }
            "search_web" -> directTools.searchWeb(
                query = args.str("query"),
                engine = args.str("engine", "google")
            )
            "prepare_comment" -> directTools.prepareComment(
                platform = args.str("platform", "current app"),
                text = args.str("text"),
                userConfirmed = trustedApproved,
                allowHandsFreeDraft = allowHandsFreeDraft
            )
            "browser_action" -> {
                val action = args.str("action").trim()
                val value = args.str("value").trim()
                val callback = onBrowserAction
                if (callback == null) {
                    fail("browser_action", "browser_unavailable", "Integrated AI Browser is not connected right now.")
                } else {
                    val browserGate = unifiedAgentEngine?.validateExecution(
                        modality = org.nayagram.mirahai.agent.UnifiedAgentEngine.Modality.BROWSER
                    )
                    if (browserGate is org.nayagram.mirahai.agent.UnifiedAgentEngine.ActionGateDecision.Blocked) {
                        return fail("browser_action", "agent_paused", browserGate.reason)
                    }
                    unifiedAgentEngine?.let { eng ->
                        val curStage = eng.stateFlow.value.stage
                        if (curStage in setOf(
                                org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.IDLE,
                                org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.COMPLETED,
                                org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.FAILED
                            )
                        ) {
                            eng.beginTask(
                                request = "Browser: $action $value".trim(),
                                modality = org.nayagram.mirahai.agent.UnifiedAgentEngine.Modality.BROWSER,
                                persona = prefs.getPersona(),
                                allowDuplicate = true
                            )
                        }
                        if (eng.stateFlow.value.stage !=
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.NETWORK_INTERRUPTED
                        ) {
                            eng.transitionStage(
                                org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.EXECUTE,
                                "Browser action: $action"
                            )
                        }
                    }
                    val outcome = callback(action, value)
                    val blocked = outcome.startsWith("Blocked", ignoreCase = true) ||
                        outcome.startsWith("Unknown", ignoreCase = true) ||
                        outcome.startsWith("Rejected", ignoreCase = true) ||
                        outcome.startsWith("Please confirm", ignoreCase = true)
                    val failed = outcome.startsWith("No tabs", ignoreCase = true) ||
                        outcome.startsWith("Failed", ignoreCase = true) ||
                        outcome.startsWith("Error", ignoreCase = true) ||
                        outcome.startsWith("Invalid", ignoreCase = true) ||
                        outcome.startsWith("Cannot", ignoreCase = true)
                    unifiedAgentEngine?.transitionStage(
                        if (blocked || failed) {
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.FAILED
                        } else {
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.VERIFY
                        },
                        outcome.take(100)
                    )
                    VerifiedActionResult(
                        status = when {
                            blocked -> TaskExecutionStatus.BLOCKED
                            failed -> TaskExecutionStatus.FAILED
                            else -> TaskExecutionStatus.SUCCESS
                        },
                        tool = "browser_action",
                        actionDispatched = !blocked && !failed,
                        verified = !blocked && !failed,
                        verificationNote = outcome
                    ).toToolJson()
                }
            }
            "open_recent_activity" -> {
                onOpenRecentActivity()
                VerifiedActionResult(
                    status = TaskExecutionStatus.SUCCESS,
                    tool = "open_recent_activity",
                    actionDispatched = true,
                    verified = true,
                    verificationNote = "Opened Mirah AI Recent Activity screen."
                ).toToolJson()
            }
            "call_contact" -> directTools.callContact(
                name = args.str("name"),
                userConfirmed = trustedApproved // True only after consumed OneShotApprovalGate UI decision.
            )
            "set_voice" -> handleSetVoice(args.str("name"))
            "task_done" -> {
                val summary = args.str("summary")
                val snapshot = ResultVerifier.TaskOutcomeSummary(
                    totalConsequential = totalConsequential,
                    succeeded = verifiedSucceeded,
                    failed = failedSteps,
                    blocked = blockedSteps,
                    needsUserInput = needsUserInputSteps,
                    unverified = unverifiedSteps,
                    partial = partialSteps,
                )
                resetTaskState()
                val verifiedResult = ResultVerifier.verifyTaskDone(summary, snapshot)
                unifiedAgentEngine?.let { eng ->
                    if (eng.stateFlow.value.stage !in setOf(
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.PAUSED_USER_CONTROL,
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.CANCELLED,
                            org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.NETWORK_INTERRUPTED
                        )
                    ) {
                        eng.transitionStage(
                            if (verifiedResult.status == TaskExecutionStatus.SUCCESS) {
                                org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.COMPLETED
                            } else {
                                org.nayagram.mirahai.agent.UnifiedAgentEngine.LifecycleStage.FAILED
                            },
                            summary.ifBlank { verifiedResult.status.name }.take(100)
                        )
                    }
                }
                verifiedResult.toToolJson()
            }
            else -> fail(name, "unknown_tool", "Unknown tool: $name")
        }
    }

    private fun handleSetVoice(rawName: String): JsonObject {
        val matched = JarvisConstants.ALL_VOICES.firstOrNull {
            it.equals(rawName.trim(), ignoreCase = true)
        } ?: return fail(
            "set_voice",
            "invalid_voice",
            "Voice must be one of: ${JarvisConstants.ALL_VOICES.joinToString(", ")}"
        )

        prefs.setVoice(matched)
        onVoiceSwitched(matched)
        return VerifiedActionResult(
            status = TaskExecutionStatus.SUCCESS,
            tool = "set_voice",
            actionDispatched = true,
            verified = true,
            verificationNote = "Voice switched to $matched.",
            extras = mapOf("voice" to matched),
        ).toToolJson()
    }

    private fun buildDedupDigest(name: String, argMap: Map<String, String>): String {
        val scopedArgs = when (name) {
            "tap" -> {
                val label = argMap["label"].orEmpty()
                val includeSendAsCritical = !(prefs.isHandsFreeSendEnabled() && !prefs.isConfirmRoutineActionsEnabled())
                if (BlockedApps.isRiskyTapLabel(label, includeSendLabels = includeSendAsCritical)) {
                    // Critical financial/delete taps (and Send when Hands-Free Send is off) stay blocked task-wide.
                    argMap
                } else {
                    // Non-risky UI controls are scoped to the inspected screen signature
                    // so multi-step wizards with repeated button labels still work.
                    argMap + ("__screen_sig" to screenInspector.currentSnapshotSignature())
                }
            }
            "type_text" -> argMap + ("__screen_sig" to screenInspector.currentSnapshotSignature())
            else -> argMap
        }
        return dedupLedger.fingerprint(name, scopedArgs)
    }

    private fun recordAndReturn(
        tool: String,
        result: JsonObject,
        trackOutcome: Boolean,
    ): JsonObject {
        val ok = result.get("ok")?.asBoolean ?: false
        val status = parseStatus(result)
        if (trackOutcome) {
            totalConsequential++
            when (status) {
                TaskExecutionStatus.SUCCESS -> verifiedSucceeded++
                TaskExecutionStatus.PARTIAL_SUCCESS -> partialSteps++
                TaskExecutionStatus.FAILED -> failedSteps++
                TaskExecutionStatus.BLOCKED -> blockedSteps++
                TaskExecutionStatus.NEEDS_USER_INPUT -> needsUserInputSteps++
                TaskExecutionStatus.VERIFICATION_REQUIRED -> unverifiedSteps++
            }
        }
        synchronized(auditLog) {
            if (auditLog.size >= MAX_AUDIT_ENTRIES) {
                auditLog.removeFirst()
            }
            val displayStatus = status.name.lowercase().replace('_', ' ')
            auditLog.addLast(AuditEntry(System.currentTimeMillis(), tool, ok, displayStatus))
        }
        val errCode = result.get("error")?.asString.orEmpty()
        val actStatus = when {
            errCode == "cancelled" -> ActivityStatus.CANCELLED
            status == TaskExecutionStatus.SUCCESS -> ActivityStatus.COMPLETED
            status == TaskExecutionStatus.PARTIAL_SUCCESS -> ActivityStatus.INFO
            status == TaskExecutionStatus.VERIFICATION_REQUIRED -> ActivityStatus.INFO
            status == TaskExecutionStatus.NEEDS_USER_INPUT -> ActivityStatus.WAITING_CONFIRMATION
            else -> ActivityStatus.FAILED
        }
        if (tool != "wait" || actStatus == ActivityStatus.FAILED) {
            val detail = when {
                errCode == "approval_required" -> "Requires confirmation"
                errCode == "permission_denied" || errCode == "accessibility_disabled" -> "Requires permission"
                errCode == "unknown_tool" -> "Unsupported operation"
                errCode == "cancelled" -> "Cancelled"
                actStatus == ActivityStatus.FAILED && errCode.isNotBlank() -> "Failed · ${errCode.replace('_', ' ')}"
                status == TaskExecutionStatus.SUCCESS -> "Completed"
                status == TaskExecutionStatus.VERIFICATION_REQUIRED -> "Dispatched — check screen"
                status == TaskExecutionStatus.NEEDS_USER_INPUT -> "Requires confirmation"
                status == TaskExecutionStatus.BLOCKED -> "Blocked by safety policy"
                else -> status.name.lowercase().replace('_', ' ')
            }
            val personaLabel = org.nayagram.mirahai.data.BrandTypography.formatDisplayName(prefs.getPersona().displayName)
            onActivityEvent?.invoke(ActivityCategory.ACTION, actStatus, "$personaLabel · ${formatToolTitle(tool)}", detail)
            // Never drop a generic FAILED/Completed pill at screen center for non-coordinate
            // tools (e.g. inspect_screen, lookup_contact, task_done). ScreenInspector emits
            // real button-pinned completion/failure cursor events for tap & type_text.
            val emitPostCursor = tool in setOf("open_app", "open_url", "open_settings") &&
                actStatus == ActivityStatus.COMPLETED
            if (emitPostCursor) {
                onCursorEvent?.invoke(
                    ActionCursorEvent(
                        targetDescription = "${formatToolTitle(tool)} · Done",
                        actionType = tool,
                        state = CursorState.COMPLETED,
                        resultStatus = detail,
                        normalizedX = 0.5f,
                        normalizedY = 0.48f,
                        isCrossAppTransition = true
                    )
                )
            }
        }
        return result
    }

    private fun parseStatus(result: JsonObject): TaskExecutionStatus {
        val raw = result.get("status")?.asString
        if (!raw.isNullOrBlank()) {
            return runCatching { TaskExecutionStatus.valueOf(raw.uppercase()) }
                .getOrDefault(TaskExecutionStatus.VERIFICATION_REQUIRED)
        }
        return if (result.get("ok")?.asBoolean == true) {
            TaskExecutionStatus.SUCCESS
        } else {
            TaskExecutionStatus.FAILED
        }
    }

    private fun buildRepeatSignature(name: String, args: JsonObject): String {
        // Never include typed text in any diagnostic or signature log.
        return when (name) {
            "type_text" -> "$name:${args.int("number")}:${args.str("label")}"
            else -> "$name:$args"
        }
    }

    private fun fail(tool: String, error: String, hint: String): JsonObject {
        return ResultVerifier.classifyError(
            tool = tool,
            errorCode = error,
            hint = hint,
            actionDispatched = false,
        ).toToolJson()
    }

    private fun JsonObject.str(key: String, default: String = ""): String {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else el.asString
    }

    private fun JsonObject.int(key: String, default: Int = 0): Int {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else runCatching { el.asInt }.getOrDefault(default)
    }

    private fun JsonObject.long(key: String, default: Long = 0L): Long {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else runCatching { el.asLong }.getOrDefault(default)
    }

    private fun JsonObject.bool(key: String, default: Boolean = false): Boolean {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else runCatching { el.asBoolean }.getOrDefault(default)
    }

    private fun formatToolTitle(tool: String): String = when (tool) {
        "inspect_screen" -> "Inspecting screen"
        "tap" -> "Tap screen control"
        "type_text" -> "Enter text"
        "scroll" -> "Scroll screen"
        "press_key" -> "System navigation"
        "open_app" -> "Open app"
        "open_url" -> "Open link"
        "browser_action" -> "AI Browser action"
        "play_media" -> "Play media"
        "media_control" -> "Media playback control"
        "open_settings" -> "Open settings"
        "prepare_message" -> "Prepare message"
        "call_contact" -> "Prepare call"
        "switch_voice" -> "Switch voice"
        "get_device_status" -> "Check device status"
        "task_done" -> "Task verification"
        else -> tool.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    companion object {
        private const val MAX_STEPS = 25
        private const val TOOL_TIMEOUT_SECONDS = 8L
        private const val MAX_AUDIT_ENTRIES = 50
    }
}
