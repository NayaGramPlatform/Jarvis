package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.ToolRiskClassifier
import org.nayagram.mirahai.live.PromptBuilder
import org.nayagram.mirahai.tools.BlockedApps
import org.nayagram.mirahai.tools.ToolDispatchGuard

class Phase10HandsFreeSocialAndAppTest {

    @Test
    fun handsFreeModeAllowsAllSocialMediaAndAppBuilderActionsWithoutPopup() {
        val socialAndBuilderLabels = listOf(
            "Subscribe",
            "Like",
            "Follow",
            "Comment",
            "Reply",
            "Share",
            "Send",
            "Post",
            "Publish",
            "Submit",
            "Create",
            "Generate",
            "Build",
            "পাঠান",
            "পাঠিয়ে দিন",
            "পোস্ট করুন",
            "প্রকাশ করুন",
            "সাবমিট করুন",
            "নিশ্চিত করুন"
        )
        socialAndBuilderLabels.forEach { label ->
            assertFalse(
                "Expected '$label' allowed in Hands-Free Mode (includeSendLabels = false)",
                BlockedApps.isRiskyTapLabel(label, includeSendLabels = false)
            )
            val args = mapOf("number" to "3", "label" to label)
            assertFalse(
                "ToolRiskClassifier must allow '$label' without popup in Smart Hands-Free Mode",
                ToolRiskClassifier.requiresTrustedApproval(
                    toolName = "tap",
                    arguments = args,
                    confirmRoutineActions = false,
                    allowVoiceSendTaps = true
                )
            )
            assertEquals(
                ToolDispatchGuard.Decision.Allowed,
                ToolDispatchGuard.evaluate(
                    toolName = "tap",
                    arguments = args,
                    cancelled = false,
                    confirmRoutineActions = false,
                    allowVoiceSendTaps = true
                )
            )
        }
    }

    @Test
    fun criticalFinancialAndDestructiveTapsStayProtectedEvenInHandsFreeMode() {
        val criticalLabels = listOf(
            "Pay now",
            "Buy",
            "Checkout",
            "Purchase",
            "Transfer",
            "Place order",
            "Confirm payment",
            "Delete",
            "Remove",
            "পেমেন্ট",
            "মুছুন",
            "ডিলিট",
            "ট্রান্সফার",
            "অর্ডার করুন",
            "কিনুন"
        )
        criticalLabels.forEach { label ->
            assertTrue(
                "Critical label '$label' MUST stay protected",
                BlockedApps.isRiskyTapLabel(label, includeSendLabels = false)
            )
            val decision = ToolDispatchGuard.evaluate(
                toolName = "tap",
                arguments = mapOf("number" to "1", "label" to label),
                cancelled = false,
                confirmRoutineActions = false,
                allowVoiceSendTaps = true
            )
            assertTrue("Expected Denied for critical label '$label'", decision is ToolDispatchGuard.Decision.Denied)
        }
    }

    @Test
    fun strictModeAndDisabledVoiceSendStillGuardSendAndPostLabels() {
        assertTrue(BlockedApps.isRiskyTapLabel("Send", includeSendLabels = true))
        assertTrue(BlockedApps.isRiskyTapLabel("Post", includeSendLabels = true))
        assertTrue(BlockedApps.isRiskyTapLabel("পোস্ট করুন", includeSendLabels = true))
        assertTrue(
            ToolRiskClassifier.requiresTrustedApproval(
                toolName = "tap",
                arguments = mapOf("number" to "5", "label" to "Post"),
                confirmRoutineActions = false,
                allowVoiceSendTaps = false
            )
        )
        assertTrue(
            ToolRiskClassifier.requiresTrustedApproval(
                toolName = "tap",
                arguments = mapOf("number" to "5", "label" to "Subscribe"),
                confirmRoutineActions = true,
                allowVoiceSendTaps = true
            )
        )
    }

    @Test
    fun promptIncludesHandsFreeSocialAndAppCreationGuidance() {
        val prompt = PromptBuilder.build(userName = "Boss", language = "bn")
        assertTrue(prompt.contains("VOICE SOCIAL MEDIA & YOUTUBE WORKFLOW"))
        assertTrue(prompt.contains("VOICE APP-CREATION WORKFLOW"))
        assertTrue(prompt.contains("Subscribe/Like/Follow"))
        assertTrue(prompt.contains("Create/Generate/Build/Submit"))
        assertTrue(prompt.contains("execute DIRECTLY with NO pop-up"))
    }
}
