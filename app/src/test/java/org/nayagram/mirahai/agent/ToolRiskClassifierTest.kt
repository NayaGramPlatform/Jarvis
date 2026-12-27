package org.nayagram.mirahai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolRiskClassifierTest {

    @Test
    fun onlyReadOnlyToolsAreCurrentlyAllowedWithoutApproval() {
        listOf("inspect_screen", "wait", "task_done").forEach { tool ->
            assertEquals(AgentActionRisk.READ_ONLY_LOCAL, ToolRiskClassifier.riskFor(tool))
            assertFalse(ToolRiskClassifier.requiresTrustedApproval(tool))
        }
    }

    @Test
    fun everyKnownConsequentialToolRequiresTrustedApproval() {
        val expectedDeviceChangeTools = listOf(
            "tap", "type_text", "scroll", "press_key",
            "open_app", "open_url", "media_control", "set_volume",
            "set_flashlight", "set_alarm", "set_timer", "set_voice"
        )

        expectedDeviceChangeTools.forEach { tool ->
            assertEquals(AgentActionRisk.DEVICE_CHANGE, ToolRiskClassifier.riskFor(tool))
            assertTrue(ToolRiskClassifier.requiresTrustedApproval(tool))
        }

        assertEquals(
            AgentActionRisk.EXTERNAL_COMMUNICATION,
            ToolRiskClassifier.riskFor("call_contact")
        )
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("call_contact"))
    }

    @Test
    fun unknownToolsFailClosed() {
        assertEquals(null, ToolRiskClassifier.riskFor("unexpected_tool"))
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("unexpected_tool"))
    }
}
