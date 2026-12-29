package org.nayagram.mirahai.tools

import org.nayagram.mirahai.agent.ActionIdempotencyClass
import org.nayagram.mirahai.agent.TaskExecutionStatus
import org.nayagram.mirahai.agent.VerifiedActionResult

/**
 * Pure, JVM-testable verification rules that convert observed execution facts
 * into honest [TaskExecutionStatus] outcomes.
 */
object ResultVerifier {

    data class TaskOutcomeSummary(
        val totalConsequential: Int,
        val succeeded: Int,
        val failed: Int,
        val blocked: Int,
        val needsUserInput: Int,
        val unverified: Int,
        val partial: Int,
    )

    enum class GestureOutcome {
        COMPLETED,
        CANCELLED,
        REJECTED,
        TIMED_OUT,
    }

    fun idempotencyFor(toolName: String, args: Map<String, String>): ActionIdempotencyClass {
        return when (toolName.trim()) {
            "inspect_screen", "wait", "task_done" -> ActionIdempotencyClass.READ_ONLY
            "set_volume", "set_flashlight", "set_voice", "open_app", "open_settings", "play_media", "scroll" ->
                ActionIdempotencyClass.IDEMPOTENT_STATE
            "media_control" -> when (args["action"]?.lowercase()?.trim()) {
                "play", "pause", "stop" -> ActionIdempotencyClass.IDEMPOTENT_STATE
                else -> ActionIdempotencyClass.NON_IDEMPOTENT
            }
            "press_key" -> when (args["key"]?.lowercase()?.trim()) {
                "enter" -> ActionIdempotencyClass.NON_IDEMPOTENT
                else -> ActionIdempotencyClass.IDEMPOTENT_STATE
            }
            "tap", "type_text", "set_alarm", "set_timer", "call_contact", "prepare_message", "open_url" ->
                ActionIdempotencyClass.NON_IDEMPOTENT
            else -> ActionIdempotencyClass.NON_IDEMPOTENT
        }
    }

    fun classifyError(
        tool: String,
        errorCode: String,
        hint: String,
        actionDispatched: Boolean = false,
    ): VerifiedActionResult {
        val status = when (errorCode) {
            "blocked_app",
            "blocked_text",
            "approval_required",
            "confirmation_unavailable",
            "cancelled",
            "step_limit",
            "duplicate_blocked",
            "stuck",
            "unknown_tool",
            "accessibility_disabled" -> TaskExecutionStatus.BLOCKED

            "needs_confirmation",
            "ambiguous_contact",
            "permission_denied",
            "auth_required",
            "captcha_detected" -> TaskExecutionStatus.NEEDS_USER_INPUT

            "timeout" -> if (actionDispatched) {
                TaskExecutionStatus.VERIFICATION_REQUIRED
            } else {
                TaskExecutionStatus.FAILED
            }

            else -> TaskExecutionStatus.FAILED
        }
        val retryAllowed = !actionDispatched && status == TaskExecutionStatus.FAILED &&
            errorCode in setOf("stale_screen", "label_mismatch")
        return VerifiedActionResult(
            status = status,
            tool = tool,
            actionDispatched = actionDispatched,
            verified = false,
            verificationNote = hint,
            errorCode = errorCode,
            hint = hint,
            retryAllowed = retryAllowed,
        )
    }

    fun verifyUiAction(
        tool: String,
        screenChanged: Boolean,
        loading: Boolean,
        isToggleOrCheckable: Boolean = false,
        previousChecked: Boolean? = null,
        currentChecked: Boolean? = null,
        gestureOutcome: GestureOutcome? = null,
    ): VerifiedActionResult {
        if (gestureOutcome == GestureOutcome.CANCELLED || gestureOutcome == GestureOutcome.REJECTED) {
            return VerifiedActionResult(
                status = TaskExecutionStatus.FAILED,
                tool = tool,
                actionDispatched = false,
                verified = false,
                stateChanged = screenChanged,
                verificationNote = "Gesture was ${gestureOutcome.name.lowercase()} by Android before completing.",
                errorCode = "gesture_${gestureOutcome.name.lowercase()}",
                retryAllowed = false,
            )
        }
        if (gestureOutcome == GestureOutcome.TIMED_OUT) {
            return VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = tool,
                actionDispatched = true,
                verified = false,
                stateChanged = screenChanged,
                verificationNote = "Gesture dispatch timed out waiting for completion; do not retry blindly.",
                errorCode = "gesture_timeout",
                retryAllowed = false,
            )
        }
        if (loading) {
            return VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = tool,
                actionDispatched = true,
                verified = false,
                stateChanged = screenChanged,
                verificationNote = "Action was dispatched, but the screen is still loading or changing.",
                retryAllowed = false,
            )
        }
        if (isToggleOrCheckable && previousChecked != null && currentChecked != null) {
            return if (previousChecked != currentChecked) {
                VerifiedActionResult(
                    status = TaskExecutionStatus.SUCCESS,
                    tool = tool,
                    actionDispatched = true,
                    verified = true,
                    stateChanged = true,
                    verificationNote = "Toggle state changed from ${checkedLabel(previousChecked)} to ${checkedLabel(currentChecked)}.",
                    retryAllowed = false,
                )
            } else {
                VerifiedActionResult(
                    status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                    tool = tool,
                    actionDispatched = true,
                    verified = false,
                    stateChanged = screenChanged,
                    verificationNote = "Toggle state remained ${checkedLabel(currentChecked)} after action; verify before retrying.",
                    retryAllowed = false,
                )
            }
        }
        return if (screenChanged) {
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = tool,
                actionDispatched = true,
                verified = false,
                stateChanged = true,
                verificationNote = "Action was dispatched and screen state changed; confirm the expected outcome in the returned elements.",
                retryAllowed = false,
            )
        } else {
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = tool,
                actionDispatched = true,
                verified = false,
                stateChanged = false,
                verificationNote = "Action was dispatched, but no screen change was detected; inspect carefully and do not repeat consequential taps blindly.",
                retryAllowed = false,
            )
        }
    }

    fun verifyTypeText(
        textApplied: Boolean,
        submitAttempted: Boolean,
        submitApplied: Boolean,
        screenChanged: Boolean,
        loading: Boolean,
    ): VerifiedActionResult {
        if (!textApplied) {
            return VerifiedActionResult(
                status = TaskExecutionStatus.FAILED,
                tool = "type_text",
                actionDispatched = false,
                verified = false,
                stateChanged = screenChanged,
                verificationNote = "Could not apply text to the target field.",
                errorCode = "type_failed",
                retryAllowed = false,
            )
        }
        if (submitAttempted && !submitApplied) {
            return VerifiedActionResult(
                status = TaskExecutionStatus.PARTIAL_SUCCESS,
                tool = "type_text",
                actionDispatched = true,
                verified = false,
                stateChanged = screenChanged,
                verificationNote = "Text was entered, but submitting the field failed or is unsupported on this Android version.",
                errorCode = "submit_failed",
                retryAllowed = false,
            )
        }
        if (submitAttempted && (loading || !screenChanged)) {
            return VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "type_text",
                actionDispatched = true,
                verified = false,
                stateChanged = screenChanged,
                verificationNote = "Text was entered and submit was dispatched; confirm the resulting screen before retrying.",
                retryAllowed = false,
            )
        }
        return if (submitAttempted) {
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "type_text",
                actionDispatched = true,
                verified = false,
                stateChanged = true,
                verificationNote = "Text entered and submit changed the screen; verify the expected result in the returned elements.",
                retryAllowed = false,
            )
        } else {
            VerifiedActionResult(
                status = TaskExecutionStatus.SUCCESS,
                tool = "type_text",
                actionDispatched = true,
                verified = true,
                stateChanged = screenChanged,
                verificationNote = "Text entry action succeeded without submission.",
                retryAllowed = false,
            )
        }
    }

    fun verifyVolume(
        beforeLevel: Int,
        requestedTarget: Int?,
        actualLevel: Int,
        actualPercent: Int,
    ): VerifiedActionResult {
        val extras = mapOf("percent" to actualPercent.toString())
        return when {
            requestedTarget != null && actualLevel == requestedTarget -> VerifiedActionResult(
                status = TaskExecutionStatus.SUCCESS,
                tool = "set_volume",
                actionDispatched = true,
                verified = true,
                stateChanged = actualLevel != beforeLevel,
                verificationNote = "Media volume verified at $actualPercent%.",
                extras = extras,
            )
            requestedTarget != null && actualLevel != beforeLevel -> VerifiedActionResult(
                status = TaskExecutionStatus.PARTIAL_SUCCESS,
                tool = "set_volume",
                actionDispatched = true,
                verified = false,
                stateChanged = true,
                verificationNote = "Media volume changed to $actualPercent%, but did not reach the requested level (system/DND limit may apply).",
                extras = extras,
            )
            requestedTarget != null && actualLevel == beforeLevel && beforeLevel != requestedTarget -> VerifiedActionResult(
                status = TaskExecutionStatus.FAILED,
                tool = "set_volume",
                actionDispatched = true,
                verified = false,
                stateChanged = false,
                verificationNote = "Media volume remained at $actualPercent% after adjustment.",
                errorCode = "volume_unchanged",
                extras = extras,
            )
            actualLevel != beforeLevel -> VerifiedActionResult(
                status = TaskExecutionStatus.SUCCESS,
                tool = "set_volume",
                actionDispatched = true,
                verified = true,
                stateChanged = true,
                verificationNote = "Media volume adjusted to $actualPercent%.",
                extras = extras,
            )
            else -> VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "set_volume",
                actionDispatched = true,
                verified = false,
                stateChanged = false,
                verificationNote = "Media volume reads $actualPercent% (unchanged; may already be at min/max or muted).",
                extras = extras,
            )
        }
    }

    fun verifyAppLaunch(
        appLabel: String,
        targetPackage: String,
        observedPackage: String?,
        priorPackage: String?,
    ): VerifiedActionResult {
        val extras = buildMap {
            put("package", targetPackage)
            if (!observedPackage.isNullOrBlank()) put("observed_package", observedPackage)
        }
        return when {
            observedPackage == targetPackage -> VerifiedActionResult(
                status = TaskExecutionStatus.SUCCESS,
                tool = "open_app",
                actionDispatched = true,
                verified = true,
                stateChanged = priorPackage != observedPackage,
                verificationNote = "Verified $appLabel is now in the foreground.",
                extras = extras,
            )
            !observedPackage.isNullOrBlank() && observedPackage != priorPackage -> VerifiedActionResult(
                status = TaskExecutionStatus.PARTIAL_SUCCESS,
                tool = "open_app",
                actionDispatched = true,
                verified = false,
                stateChanged = true,
                verificationNote = "Launch intent was sent for $appLabel, but foreground switched to $observedPackage (possible chooser or permission dialog).",
                extras = extras,
            )
            else -> VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "open_app",
                actionDispatched = true,
                verified = false,
                stateChanged = null,
                verificationNote = "Launch request sent for $appLabel, but foreground transition could not be confirmed.",
                extras = extras,
            )
        }
    }

    fun verifyFlashlight(targetOn: Boolean, observedOn: Boolean?): VerifiedActionResult {
        val desiredLabel = if (targetOn) "on" else "off"
        return if (observedOn == targetOn) {
            VerifiedActionResult(
                status = TaskExecutionStatus.SUCCESS,
                tool = "set_flashlight",
                actionDispatched = true,
                verified = true,
                verificationNote = "Flashlight verified $desiredLabel.",
            )
        } else {
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "set_flashlight",
                actionDispatched = true,
                verified = false,
                verificationNote = "Flashlight toggle requested ($desiredLabel), but hardware torch callback did not confirm state change.",
            )
        }
    }

    fun verifyMediaControl(
        action: String,
        wasActive: Boolean,
        isActiveAfter: Boolean,
    ): VerifiedActionResult {
        val normalized = action.lowercase().trim()
        val verified = when (normalized) {
            "play" -> isActiveAfter
            "pause", "stop" -> !isActiveAfter
            "play_pause", "toggle" -> wasActive != isActiveAfter
            else -> false
        }
        return if (verified) {
            VerifiedActionResult(
                status = TaskExecutionStatus.SUCCESS,
                tool = "media_control",
                actionDispatched = true,
                verified = true,
                stateChanged = wasActive != isActiveAfter,
                verificationNote = "Media control '$normalized' verified (audio active=$isActiveAfter).",
            )
        } else {
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "media_control",
                actionDispatched = true,
                verified = false,
                stateChanged = wasActive != isActiveAfter,
                verificationNote = "Media key '$normalized' was dispatched, but playback state could not be confirmed.",
            )
        }
    }

    fun verifyTaskDone(summary: String, outcomes: TaskOutcomeSummary): VerifiedActionResult {
        val hasIssues = outcomes.failed > 0 || outcomes.blocked > 0 ||
            outcomes.needsUserInput > 0 || outcomes.partial > 0
        val status = when {
            hasIssues -> TaskExecutionStatus.PARTIAL_SUCCESS
            else -> TaskExecutionStatus.VERIFICATION_REQUIRED
        }
        val note = when {
            hasIssues -> "Task loop closed with unresolved outcomes " +
                "(failed=${outcomes.failed}, blocked=${outcomes.blocked}, " +
                "needs_user_input=${outcomes.needsUserInput}, partial=${outcomes.partial}, " +
                "unverified=${outcomes.unverified}). Do not claim full success."
            else -> "Task loop closed. Completion is not verified by this tool; " +
                "report success only if the observed result already proves it."
        }
        return VerifiedActionResult(
            status = status,
            tool = "task_done",
            actionDispatched = false,
            verified = false,
            verificationNote = note,
            retryAllowed = false,
            extras = mapOf(
                "summary" to summary,
                "consequential_steps" to outcomes.totalConsequential.toString(),
                "verified_steps" to outcomes.succeeded.toString(),
                "failed_steps" to outcomes.failed.toString(),
                "blocked_steps" to outcomes.blocked.toString(),
                "needs_user_input_steps" to outcomes.needsUserInput.toString(),
                "unverified_steps" to outcomes.unverified.toString(),
                "partial_steps" to outcomes.partial.toString(),
            ),
        )
    }

    private fun checkedLabel(checked: Boolean): String = if (checked) "checked" else "unchecked"
}
