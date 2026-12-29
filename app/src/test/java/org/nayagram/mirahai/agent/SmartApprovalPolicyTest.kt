package org.nayagram.mirahai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.tools.ToolDispatchGuard

class SmartApprovalPolicyTest {

    @Test
    fun smartModeAllowsRoutineUserRequestedActionsWithoutPopup() {
        val routineTools = listOf(
            "open_app" to mapOf("app_name" to "YouTube"),
            "open_url" to mapOf("url" to "https://example.com"),
            "scroll" to mapOf("direction" to "down"),
            "press_key" to mapOf("key" to "back"),
            "media_control" to mapOf("action" to "pause"),
            "set_volume" to mapOf("percent" to "50"),
            "set_flashlight" to mapOf("on" to "true"),
            "set_alarm" to mapOf("hour" to "7", "minute" to "0"),
            "set_timer" to mapOf("seconds" to "60"),
            "set_voice" to mapOf("name" to "Kore"),
            "tap" to mapOf("number" to "1", "label" to "Search"),
            "type_text" to mapOf("number" to "2", "label" to "Search", "text" to "cats"),
            "search_web" to mapOf("query" to "Islamic history", "engine" to "youtube"),
            "prepare_message" to mapOf("recipient" to "Rahim", "body" to "Assalamu Alaikum", "channel" to "whatsapp"),
            "prepare_comment" to mapOf("platform" to "YouTube", "text" to "Great video!")
        )
        routineTools.forEach { (tool, args) ->
            assertFalse(
                "Smart mode should allow $tool without confirmation",
                ToolRiskClassifier.requiresTrustedApproval(tool, args, confirmRoutineActions = false)
            )
            assertEquals(
                ToolDispatchGuard.Decision.Allowed,
                ToolDispatchGuard.evaluate(tool, args, cancelled = false, confirmRoutineActions = false)
            )
        }
    }

    @Test
    fun smartModeStillProtectsCallsRiskyTapsAndUnknownTools() {
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("call_contact", mapOf("name" to "Mom"), confirmRoutineActions = false))
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("tap", mapOf("number" to "3", "label" to "Pay now"), confirmRoutineActions = false))
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("tap", mapOf("number" to "4", "label" to "Delete"), confirmRoutineActions = false))
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("tap", mapOf("number" to "5", "label" to "পেমেন্ট"), confirmRoutineActions = false))
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("unknown_tool", emptyMap(), confirmRoutineActions = false))

        val deniedCall = ToolDispatchGuard.evaluate("call_contact", mapOf("name" to "Mom"), cancelled = false, confirmRoutineActions = false)
        assertTrue(deniedCall is ToolDispatchGuard.Decision.Denied)
        val deniedPay = ToolDispatchGuard.evaluate("tap", mapOf("number" to "3", "label" to "Send"), cancelled = false, confirmRoutineActions = false)
        assertTrue(deniedPay is ToolDispatchGuard.Decision.Denied)
    }

    @Test
    fun strictModeStillRequiresConfirmationForEveryDeviceChange() {
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("open_app", mapOf("app_name" to "YouTube"), confirmRoutineActions = true))
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("tap", mapOf("number" to "1", "label" to "Search"), confirmRoutineActions = true))
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("prepare_message", mapOf("recipient" to "Rahim", "body" to "Hi"), confirmRoutineActions = true))
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("prepare_comment", mapOf("platform" to "YouTube", "text" to "Nice"), confirmRoutineActions = true))
    }
}
