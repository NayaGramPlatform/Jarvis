package org.nayagram.mirahai.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.TaskExecutionStatus

class TaskDoneHonestyTest {

    @Test
    fun taskDoneNeverClaimsSelfVerificationWhenAllStepsVerified() {
        val result = ResultVerifier.verifyTaskDone(
            summary = "Volume adjusted",
            outcomes = ResultVerifier.TaskOutcomeSummary(
                totalConsequential = 1,
                succeeded = 1,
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
        assertEquals("Volume adjusted", result.toToolJson().get("summary").asString)
    }

    @Test
    fun taskDoneReportsPartialSuccessWhenAnyPriorStepFailedOrBlocked() {
        val result = ResultVerifier.verifyTaskDone(
            summary = "Tried to send message",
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
        assertTrue(result.verificationNote.contains("Do not claim full success"))
        assertEquals("1", result.toToolJson().get("failed_steps").asString)
        assertEquals("1", result.toToolJson().get("blocked_steps").asString)
    }
}
