package org.nayagram.mirahai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolRiskClassifierTest {

    @Test
    fun onlyReadOnlyToolsAreCurrentlyAllowedWithoutApproval() {
        listOf("inspect_screen", "wait", "lookup_contact", "open_recent_activity", "task_done").forEach { tool ->
            assertEquals(AgentActionRisk.READ_ONLY_LOCAL, ToolRiskClassifier.riskFor(tool))
            assertFalse(ToolRiskClassifier.requiresTrustedApproval(tool))
        }
    }

    @Test
    fun everyKnownConsequentialToolRequiresTrustedApproval() {
        val expectedDeviceChangeTools = listOf(
            "tap", "type_text", "scroll", "press_key",
            "open_app", "open_url", "search_web", "play_media", "media_control", "open_settings", "set_volume",
            "set_flashlight", "set_alarm", "set_timer", "set_voice"
        )

        expectedDeviceChangeTools.forEach { tool ->
            assertEquals(AgentActionRisk.DEVICE_CHANGE, ToolRiskClassifier.riskFor(tool))
            assertTrue(ToolRiskClassifier.requiresTrustedApproval(tool))
        }

        listOf("call_contact", "prepare_message", "prepare_comment").forEach { tool ->
            assertEquals(
                AgentActionRisk.EXTERNAL_COMMUNICATION,
                ToolRiskClassifier.riskFor(tool)
            )
            assertTrue(ToolRiskClassifier.requiresTrustedApproval(tool))
        }
    }

    @Test
    fun unknownToolsFailClosed() {
        assertEquals(null, ToolRiskClassifier.riskFor("unexpected_tool"))
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("unexpected_tool"))
    }
}
