package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.ActionRiskTier
import org.nayagram.mirahai.agent.ToolRiskClassifier
import org.nayagram.mirahai.audio.SpeechSpeedPolicy
import org.nayagram.mirahai.data.BrandTypography
import org.nayagram.mirahai.live.PromptBuilder
import org.nayagram.mirahai.tools.ActionDeduplicationLedger
import org.nayagram.mirahai.tools.ActionIdempotencyClass
import org.nayagram.mirahai.tools.TaskExecutionStatus
import org.nayagram.mirahai.tools.ToolDispatchGuard

class Phase9ApprovalAndVoiceTest {

    @Test
    fun safeRoutineActionsClassifyAsLevelAAndRunWithoutPopup() {
        val levelATools = listOf(
            "open_app" to mapOf("app_name" to "YouTube"),
            "open_app" to mapOf("app_name" to "Qalbe Salim"),
            "press_key" to mapOf("key" to "home"),
            "press_key" to mapOf("key" to "back"),
            "open_settings" to mapOf("panel" to "wifi"),
            "open_url" to mapOf("url" to "https://example.com"),
            "search_web" to mapOf("query" to "islamic documentary"),
            "play_media" to mapOf("query" to "nasheed"),
            "media_control" to mapOf("action" to "pause"),
            "set_volume" to mapOf("percent" to "60"),
            "set_flashlight" to mapOf("on" to "false"),
            "set_alarm" to mapOf("hour" to "6", "minute" to "30"),
            "set_timer" to mapOf("seconds" to "120"),
            "set_voice" to mapOf("name" to "Kore"),
            "scroll" to mapOf("direction" to "down"),
            "type_text" to mapOf("number" to "1", "label" to "Search", "text" to "quran"),
            "tap" to mapOf("number" to "2", "label" to "Videos")
        )
        levelATools.forEach { (tool, args) ->
            assertEquals("Expected SAFE_ROUTINE for $tool", ActionRiskTier.SAFE_ROUTINE, ToolRiskClassifier.tierFor(tool, args))
            assertFalse("No popup expected for $tool in Smart Mode", ToolRiskClassifier.requiresTrustedApproval(tool, args, confirmRoutineActions = false))
            assertEquals(
                ToolDispatchGuard.Decision.Allowed,
                ToolDispatchGuard.evaluate(tool, args, cancelled = false, confirmRoutineActions = false)
            )
        }
    }

    @Test
    fun repeatedAndConsecutiveSafeActionsNeverPromptInSmartMode() {
        val sequence = listOf(
            "open_app" to mapOf("app_name" to "YouTube"),
            "open_app" to mapOf("app_name" to "YouTube"),
            "press_key" to mapOf("key" to "home"),
            "open_app" to mapOf("app_name" to "Settings"),
            "press_key" to mapOf("key" to "home")
        )
        sequence.forEach { (tool, args) ->
            assertEquals(
                ToolDispatchGuard.Decision.Allowed,
                ToolDispatchGuard.evaluate(tool, args, cancelled = false, confirmRoutineActions = false)
            )
        }
    }

    @Test
    fun draftHelpersAreLevelBAndConsequentialActionsStayLevelC() {
        assertEquals(ActionRiskTier.SENSITIVE_REVERSIBLE, ToolRiskClassifier.tierFor("prepare_message", mapOf("body" to "Salam")))
        assertEquals(ActionRiskTier.SENSITIVE_REVERSIBLE, ToolRiskClassifier.tierFor("prepare_comment", mapOf("text" to "Nice")))
        assertEquals(ActionRiskTier.CONSEQUENTIAL, ToolRiskClassifier.tierFor("call_contact", mapOf("name" to "Mom")))
        assertEquals(ActionRiskTier.CONSEQUENTIAL, ToolRiskClassifier.tierFor("tap", mapOf("label" to "Pay now")))
        assertEquals(ActionRiskTier.CONSEQUENTIAL, ToolRiskClassifier.tierFor("tap", mapOf("label" to "Delete")))
        assertEquals(ActionRiskTier.CONSEQUENTIAL, ToolRiskClassifier.tierFor("tap", mapOf("label" to "Transfer")))
        assertEquals(ActionRiskTier.CONSEQUENTIAL, ToolRiskClassifier.tierFor("unknown_future_tool"))

        // Level C actions MUST still be denied without trusted UI approval
        assertTrue(ToolDispatchGuard.evaluate("call_contact", mapOf("name" to "Mom"), cancelled = false, confirmRoutineActions = false) is ToolDispatchGuard.Decision.Denied)
        assertTrue(ToolDispatchGuard.evaluate("tap", mapOf("label" to "Pay now"), cancelled = false, confirmRoutineActions = false) is ToolDispatchGuard.Decision.Denied)
        assertTrue(ToolDispatchGuard.evaluate("tap", mapOf("label" to "Delete"), cancelled = false, confirmRoutineActions = false) is ToolDispatchGuard.Decision.Denied)
        assertTrue(ToolDispatchGuard.evaluate("unknown_future_tool", emptyMap(), cancelled = false, confirmRoutineActions = false) is ToolDispatchGuard.Decision.Denied)
    }

    @Test
    fun duplicateProtectionBlocksRepeatedNonIdempotentDispatches() {
        val ledger = ActionDeduplicationLedger()
        val digest = "sha256-test-message"
        assertNull(ledger.shouldBlockDuplicate(ActionIdempotencyClass.NON_IDEMPOTENT, digest))
        ledger.record(digest, "call_contact", dispatched = true, status = TaskExecutionStatus.VERIFICATION_REQUIRED)
        assertNotNull(ledger.shouldBlockDuplicate(ActionIdempotencyClass.NON_IDEMPOTENT, digest))
    }

    @Test
    fun promptExplicitlySuppressesVerbalPopupRequestsForSafeActions() {
        val prompt = PromptBuilder.build(userName = "Boss", language = "bn")
        assertTrue(prompt.contains("Level A safe routine actions"))
        assertTrue(prompt.contains("NEVER tell the user that a permission pop-up is coming"))
        assertTrue(prompt.contains("relaxed, unhurried, clear pace"))
    }

    @Test
    fun speechSpeedDefaultsToNatural095xAndClampsSafely() {
        assertEquals(0.95f, SpeechSpeedPolicy.DEFAULT_RATE, 0.0001f)
        assertEquals(1.0f, SpeechSpeedPolicy.NEUTRAL_PITCH, 0.0001f)
        assertEquals(SpeechSpeedPolicy.MIN_RATE, SpeechSpeedPolicy.clamp(0.4f), 0.0001f)
        assertEquals(SpeechSpeedPolicy.MAX_RATE, SpeechSpeedPolicy.clamp(2.5f), 0.0001f)
        assertEquals(SpeechSpeedPolicy.DEFAULT_RATE, SpeechSpeedPolicy.clamp(Float.NaN), 0.0001f)
        assertEquals("0.95x", SpeechSpeedPolicy.formatRate(0.95f))
        assertTrue(SpeechSpeedPolicy.labelFor(0.95f).contains("Natural"))
        assertTrue(SpeechSpeedPolicy.PRESETS.contains(0.95f))
    }

    @Test
    fun brandTypographyFormatsMirahAiCleanly() {
        assertEquals("Mirah AI", BrandTypography.formatDisplayName("MIRAH AI"))
        assertEquals("Azir AI", BrandTypography.formatDisplayName("AZIR AI"))
        assertEquals("Maya AI", BrandTypography.formatDisplayName("MAYA AI"))
        assertEquals("Mirah", BrandTypography.shortFirstName("MIRAH AI"))
        assertEquals("Mirah" to "AI", BrandTypography.splitBrandParts("MIRAH AI"))
        assertEquals("Mirah" to "AI", BrandTypography.splitBrandParts("Mirah AI"))
    }
}
