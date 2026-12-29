package org.nayagram.mirahai.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.ToolRiskClassifier

class HandsFreeSendPolicyTest {

    @Test
    fun handsFreeSendSkipsRoutineSendPopupButStillProtectsPaymentsAndDeletes() {
        assertFalse(
            ToolRiskClassifier.requiresTrustedApproval(
                toolName = "tap",
                arguments = mapOf("number" to "4", "label" to "Send"),
                confirmRoutineActions = false,
                allowVoiceSendTaps = true
            )
        )
        assertEquals(
            ToolDispatchGuard.Decision.Allowed,
            ToolDispatchGuard.evaluate(
                toolName = "tap",
                arguments = mapOf("number" to "4", "label" to "পাঠান"),
                cancelled = false,
                confirmRoutineActions = false,
                allowVoiceSendTaps = true
            )
        )
        listOf("Pay now", "Delete", "Transfer money", "Place order", "পেমেন্ট করুন", "মুছুন").forEach { label ->
            assertTrue(
                "Critical label '$label' must stay protected",
                ToolRiskClassifier.requiresTrustedApproval(
                    toolName = "tap",
                    arguments = mapOf("number" to "1", "label" to label),
                    confirmRoutineActions = false,
                    allowVoiceSendTaps = true
                )
            )
        }
        assertTrue(
            ToolRiskClassifier.requiresTrustedApproval(
                toolName = "tap",
                arguments = mapOf("number" to "4", "label" to "Send"),
                confirmRoutineActions = true,
                allowVoiceSendTaps = true
            )
        )
    }
}
