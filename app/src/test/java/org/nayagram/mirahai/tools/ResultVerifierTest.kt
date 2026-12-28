package org.nayagram.mirahai.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.ActionIdempotencyClass
import org.nayagram.mirahai.agent.TaskExecutionStatus

class ResultVerifierTest {

    @Test
    fun toggleStateChangeYieldsVerifiedSuccess() {
        val result = ResultVerifier.verifyUiAction(
            tool = "tap",
            screenChanged = true,
            loading = false,
            isToggleOrCheckable = true,
            previousChecked = false,
            currentChecked = true,
        )
        assertEquals(TaskExecutionStatus.SUCCESS, result.status)
        assertTrue(result.verified)
        assertTrue(result.toToolJson().get("ok").asBoolean)
        assertEquals("SUCCESS", result.toToolJson().get("status").asString)
    }

    @Test
    fun unchangedToggleOrLoadingScreenRequiresVerificationWithoutRetry() {
        val unchangedToggle = ResultVerifier.verifyUiAction(
            tool = "tap",
            screenChanged = false,
            loading = false,
            isToggleOrCheckable = true,
            previousChecked = false,
            currentChecked = false,
        )
        assertEquals(TaskExecutionStatus.VERIFICATION_REQUIRED, unchangedToggle.status)
        assertFalse(unchangedToggle.verified)
        assertFalse(unchangedToggle.retryAllowed)
        assertFalse(unchangedToggle.toToolJson().get("ok").asBoolean)

        val stillLoading = ResultVerifier.verifyUiAction(
            tool = "tap",
            screenChanged = true,
            loading = true,
        )
        assertEquals(TaskExecutionStatus.VERIFICATION_REQUIRED, stillLoading.status)
        assertFalse(stillLoading.retryAllowed)
    }

    @Test
    fun gestureCancellationFailsAndGestureTimeoutRequiresVerification() {
        val cancelled = ResultVerifier.verifyUiAction(
            tool = "tap",
            screenChanged = false,
            loading = false,
            gestureOutcome = ResultVerifier.GestureOutcome.CANCELLED,
        )
        assertEquals(TaskExecutionStatus.FAILED, cancelled.status)
        assertFalse(cancelled.actionDispatched)

        val timedOut = ResultVerifier.verifyUiAction(
            tool = "tap",
            screenChanged = false,
            loading = false,
            gestureOutcome = ResultVerifier.GestureOutcome.TIMED_OUT,
        )
        assertEquals(TaskExecutionStatus.VERIFICATION_REQUIRED, timedOut.status)
        assertTrue(timedOut.actionDispatched)
        assertFalse(timedOut.retryAllowed)

        val rejected = ResultVerifier.verifyUiAction(
            tool = "tap",
            screenChanged = false,
            loading = false,
            gestureOutcome = ResultVerifier.GestureOutcome.REJECTED,
        )
        assertEquals(TaskExecutionStatus.FAILED, rejected.status)
        assertFalse(rejected.actionDispatched)
        assertFalse(rejected.retryAllowed)
    }

    @Test
    fun typeTextDistinguishesSubmitFailureFromSuccess() {
        val partial = ResultVerifier.verifyTypeText(
            textApplied = true,
            submitAttempted = true,
            submitApplied = false,
            screenChanged = false,
            loading = false,
        )
        assertEquals(TaskExecutionStatus.PARTIAL_SUCCESS, partial.status)
        assertFalse(partial.verified)
        assertFalse(partial.toToolJson().get("ok").asBoolean)

        val enteredNoSubmit = ResultVerifier.verifyTypeText(
            textApplied = true,
            submitAttempted = false,
            submitApplied = false,
            screenChanged = true,
            loading = false,
        )
        assertEquals(TaskExecutionStatus.SUCCESS, enteredNoSubmit.status)
        assertTrue(enteredNoSubmit.verified)

        val submittedScreenChanged = ResultVerifier.verifyTypeText(
            textApplied = true,
            submitAttempted = true,
            submitApplied = true,
            screenChanged = true,
            loading = false,
        )
        assertEquals(TaskExecutionStatus.VERIFICATION_REQUIRED, submittedScreenChanged.status)
    }

    @Test
    fun volumeVerificationHandlesExactPartialAndUnchangedLevels() {
        val exact = ResultVerifier.verifyVolume(
            beforeLevel = 4,
            requestedTarget = 8,
            actualLevel = 8,
            actualPercent = 53,
        )
        assertEquals(TaskExecutionStatus.SUCCESS, exact.status)

        val partial = ResultVerifier.verifyVolume(
            beforeLevel = 4,
            requestedTarget = 12,
            actualLevel = 9,
            actualPercent = 60,
        )
        assertEquals(TaskExecutionStatus.PARTIAL_SUCCESS, partial.status)

        val failed = ResultVerifier.verifyVolume(
            beforeLevel = 4,
            requestedTarget = 10,
            actualLevel = 4,
            actualPercent = 26,
        )
        assertEquals(TaskExecutionStatus.FAILED, failed.status)
    }

    @Test
    fun appLaunchVerificationHandlesMatchChooserAndMissingCallback() {
        val exact = ResultVerifier.verifyAppLaunch(
            appLabel = "Clock",
            targetPackage = "com.android.deskclock",
            observedPackage = "com.android.deskclock",
            priorPackage = "org.nayagram.mirahai",
        )
        assertEquals(TaskExecutionStatus.SUCCESS, exact.status)

        val chooser = ResultVerifier.verifyAppLaunch(
            appLabel = "Browser",
            targetPackage = "com.example.browser",
            observedPackage = "android",
            priorPackage = "org.nayagram.mirahai",
        )
        assertEquals(TaskExecutionStatus.PARTIAL_SUCCESS, chooser.status)

        val unknown = ResultVerifier.verifyAppLaunch(
            appLabel = "Clock",
            targetPackage = "com.android.deskclock",
            observedPackage = null,
            priorPackage = null,
        )
        assertEquals(TaskExecutionStatus.VERIFICATION_REQUIRED, unknown.status)
    }

    @Test
    fun errorClassificationMapsBlockedNeedsInputAndTimeoutStates() {
        listOf("blocked_app", "blocked_text", "approval_required", "cancelled", "duplicate_blocked", "step_limit")
            .forEach { code ->
                val result = ResultVerifier.classifyError("tap", code, "blocked")
                assertEquals("Expected BLOCKED for $code", TaskExecutionStatus.BLOCKED, result.status)
                assertFalse(result.retryAllowed)
            }

        listOf("ambiguous_contact", "permission_denied", "auth_required", "captcha_detected")
            .forEach { code ->
                val result = ResultVerifier.classifyError("call_contact", code, "user needed")
                assertEquals("Expected NEEDS_USER_INPUT for $code", TaskExecutionStatus.NEEDS_USER_INPUT, result.status)
            }

        val postDispatchTimeout = ResultVerifier.classifyError("tap", "timeout", "timed out", actionDispatched = true)
        assertEquals(TaskExecutionStatus.VERIFICATION_REQUIRED, postDispatchTimeout.status)
        assertFalse(postDispatchTimeout.retryAllowed)

        val preDispatchTimeout = ResultVerifier.classifyError("tap", "timeout", "timed out", actionDispatched = false)
        assertEquals(TaskExecutionStatus.FAILED, preDispatchTimeout.status)
    }

    @Test
    fun idempotencyKeepsNavigationRepeatableAndConsequentialActionsProtected() {
        assertEquals(ActionIdempotencyClass.READ_ONLY, ResultVerifier.idempotencyFor("inspect_screen", emptyMap()))
        assertEquals(ActionIdempotencyClass.IDEMPOTENT_STATE, ResultVerifier.idempotencyFor("scroll", mapOf("direction" to "down")))
        assertEquals(ActionIdempotencyClass.IDEMPOTENT_STATE, ResultVerifier.idempotencyFor("press_key", mapOf("key" to "back")))
        assertEquals(ActionIdempotencyClass.NON_IDEMPOTENT, ResultVerifier.idempotencyFor("press_key", mapOf("key" to "enter")))
        assertEquals(ActionIdempotencyClass.NON_IDEMPOTENT, ResultVerifier.idempotencyFor("tap", mapOf("label" to "Send")))
        assertEquals(ActionIdempotencyClass.NON_IDEMPOTENT, ResultVerifier.idempotencyFor("set_alarm", mapOf("hour" to "7")))
        assertEquals(ActionIdempotencyClass.NON_IDEMPOTENT, ResultVerifier.idempotencyFor("call_contact", mapOf("name" to "Mom")))
        assertEquals(ActionIdempotencyClass.IDEMPOTENT_STATE, ResultVerifier.idempotencyFor("media_control", mapOf("action" to "pause")))
        assertEquals(ActionIdempotencyClass.NON_IDEMPOTENT, ResultVerifier.idempotencyFor("media_control", mapOf("action" to "next")))
    }

    @Test
    fun flashlightAndMediaVerificationStayHonest() {
        assertEquals(
            TaskExecutionStatus.SUCCESS,
            ResultVerifier.verifyFlashlight(targetOn = true, observedOn = true).status
        )
        assertEquals(
            TaskExecutionStatus.VERIFICATION_REQUIRED,
            ResultVerifier.verifyFlashlight(targetOn = true, observedOn = null).status
        )
        assertEquals(
            TaskExecutionStatus.SUCCESS,
            ResultVerifier.verifyMediaControl("play", wasActive = false, isActiveAfter = true).status
        )
        assertEquals(
            TaskExecutionStatus.VERIFICATION_REQUIRED,
            ResultVerifier.verifyMediaControl("next", wasActive = true, isActiveAfter = true).status
        )
    }

    @Test
    fun taskDoneNeverClaimsCompletionAndReportsUnverifiedWork() {
        val result = ResultVerifier.verifyTaskDone(
            summary = "Opened a requested page",
            outcomes = ResultVerifier.TaskOutcomeSummary(
                totalConsequential = 2,
                succeeded = 1,
                failed = 0,
                blocked = 0,
                needsUserInput = 0,
                unverified = 1,
                partial = 0,
            ),
        )
        assertEquals(TaskExecutionStatus.VERIFICATION_REQUIRED, result.status)
        assertFalse(result.verified)
        assertFalse(result.toToolJson().get("ok").asBoolean)
        assertEquals("1", result.toToolJson().get("unverified_steps").asString)
        assertEquals("1", result.toToolJson().get("verified_steps").asString)
    }

    @Test
    fun taskDoneReportsPartialWhenAnyStepFailedOrWasBlocked() {
        val result = ResultVerifier.verifyTaskDone(
            summary = "Some requested actions were not completed",
            outcomes = ResultVerifier.TaskOutcomeSummary(
                totalConsequential = 3,
                succeeded = 1,
                failed = 1,
                blocked = 1,
                needsUserInput = 0,
                unverified = 0,
                partial = 0,
            ),
        )
        assertEquals(TaskExecutionStatus.PARTIAL_SUCCESS, result.status)
        assertFalse(result.verified)
        assertFalse(result.toToolJson().get("ok").asBoolean)
        assertTrue(result.toToolJson().get("message").asString.contains("Do not claim full success"))
        assertEquals("1", result.toToolJson().get("failed_steps").asString)
        assertEquals("1", result.toToolJson().get("blocked_steps").asString)
    }

    @Test
    fun taskDoneWithNoConsequentialActionsStillRequiresIndependentEvidence() {
        val result = ResultVerifier.verifyTaskDone(
            summary = "No device actions were needed",
            outcomes = ResultVerifier.TaskOutcomeSummary(
                totalConsequential = 0,
                succeeded = 0,
                failed = 0,
                blocked = 0,
                needsUserInput = 0,
                unverified = 0,
                partial = 0,
            ),
        )
        assertEquals(TaskExecutionStatus.VERIFICATION_REQUIRED, result.status)
        assertFalse(result.verified)
        assertFalse(result.toToolJson().get("ok").asBoolean)
    }

}
