package org.nayagram.mirahai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.live.ToolDeclarations

class AndroidActionRegistryTest {
    @Test
    fun registryMatchesDeclaredToolsExactly() {
        val declared = ToolDeclarations.buildFunctionDeclarations()
        val declaredNames = (0 until declared.size())
            .map { declared[it].asJsonObject.get("name").asString }
            .toSet()
        assertEquals(24, declaredNames.size)
        assertEquals(declaredNames, AndroidActionRegistry.allNames())
    }

    @Test
    fun externalCommunicationActionsProtectCallsAndAllowDraftsHandsFreeInSmartMode() {
        listOf("call_contact", "prepare_message", "prepare_comment").forEach { name ->
            val desc = AndroidActionRegistry.descriptorFor(name)
            assertNotNull(desc)
            assertEquals(AgentActionRisk.EXTERNAL_COMMUNICATION, desc!!.risk)
            assertTrue(ToolRiskClassifier.requiresTrustedApproval(name, emptyMap(), confirmRoutineActions = true))
        }
        assertTrue(ToolRiskClassifier.requiresTrustedApproval("call_contact", emptyMap(), confirmRoutineActions = false))
        assertFalse(ToolRiskClassifier.requiresTrustedApproval("prepare_message", emptyMap(), confirmRoutineActions = false))
        assertFalse(ToolRiskClassifier.requiresTrustedApproval("prepare_comment", emptyMap(), confirmRoutineActions = false))
    }

    @Test
    fun plannerRoutesVideoMusicSettingsAndMessagingProperly() {
        val video = AndroidActionPlanner.classifyAndPlan("Play a video of space documentaries")
        assertEquals(PlannedIntentType.PLAY_VIDEO, video.intent)
        assertEquals("play_media", video.toolName)
        assertEquals("video", video.arguments["media_type"])
        assertFalse(video.requiresExplicitConfirmation)

        val music = AndroidActionPlanner.classifyAndPlan("Open my music and play it")
        assertEquals(PlannedIntentType.PLAY_MUSIC, music.intent)
        assertEquals("play_media", music.toolName)
        assertEquals("music", music.arguments["media_type"])

        val wifi = AndroidActionPlanner.classifyAndPlan("Open wifi settings")
        assertEquals(PlannedIntentType.OPEN_SETTINGS, wifi.intent)
        assertEquals("open_settings", wifi.toolName)
        assertEquals("wifi", wifi.arguments["section"])

        val sms = AndroidActionPlanner.classifyAndPlan("Send a message to Karim saying Salam")
        assertEquals(PlannedIntentType.PREPARE_MESSAGE, sms.intent)
        assertEquals("prepare_message", sms.toolName)
        assertEquals("sms", sms.arguments["channel"])
        assertEquals("Karim", sms.arguments["recipient"])
        assertEquals("Salam", sms.arguments["body"])
        assertTrue(sms.requiresExplicitConfirmation)

        val wa = AndroidActionPlanner.classifyAndPlan("Send a WhatsApp message to Rahim saying On my way")
        assertEquals(PlannedIntentType.PREPARE_MESSAGE, wa.intent)
        assertEquals("whatsapp", wa.arguments["channel"])
        assertTrue(wa.requiresExplicitConfirmation)
    }
}
