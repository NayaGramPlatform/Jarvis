package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.AndroidActionRegistry
import org.nayagram.mirahai.agent.SharedCapabilityEngine
import org.nayagram.mirahai.cursor.ActionCursorController
import org.nayagram.mirahai.cursor.ActionCursorEvent
import org.nayagram.mirahai.cursor.ActionCursorSanitizer
import org.nayagram.mirahai.cursor.CursorState
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.live.PromptBuilder

class Phase10MultiPersonaAndCursorTest {

    @Test
    fun allThreePersonasShareExactEqualToolAndCapabilityParity() {
        val report = SharedCapabilityEngine.verifyParity()
        assertTrue("Expected equal capabilities across personas: ${report.differences}", report.allEqual)
        assertEquals(3, report.profiles.size)

        val expectedTools = AndroidActionRegistry.allNames()
        val mirah = SharedCapabilityEngine.resolveFor(AssistantPersona.MIRAH)
        val maya = SharedCapabilityEngine.resolveFor(AssistantPersona.JARIF)
        val azir = SharedCapabilityEngine.resolveFor(AssistantPersona.AZIR)

        assertEquals(expectedTools, mirah.eligibleToolNames)
        assertEquals(expectedTools, maya.eligibleToolNames)
        assertEquals(expectedTools, azir.eligibleToolNames)
        assertEquals("Mirah AI", mirah.displayName)
        assertEquals("Maya AI", maya.displayName)
        assertEquals("Azir AI", azir.displayName)
        assertTrue(mirah.supportsActionCursor && maya.supportsActionCursor && azir.supportsActionCursor)
        assertTrue(mirah.supportsLiveVoice && maya.supportsLiveVoice && azir.supportsLiveVoice)
        assertTrue(mirah.supportsUserMemory && maya.supportsUserMemory && azir.supportsUserMemory)
    }

    @Test
    fun personaSwitchingPreservesIdentitySeparationAndVoiceProfiles() {
        val transitions = listOf(
            AssistantPersona.MIRAH,
            AssistantPersona.JARIF,
            AssistantPersona.AZIR,
            AssistantPersona.MIRAH
        )
        transitions.forEach { persona ->
            val prompt = PromptBuilder.build(
                userName = "Boss",
                language = "bn",
                persona = persona,
                recentConversation = "User: টেস্ট মেমোরি"
            )
            assertTrue(prompt.contains("You are ${persona.displayName}"))
            assertTrue(prompt.contains("টেস্ট মেমোরি"))
            assertTrue(prompt.contains("Continuity rule"))
        }
        assertEquals(3, AssistantPersona.entries.map { it.voiceName }.distinct().size)
    }

    @Test
    fun cursorEventsRejectFakeClickAfterFailureOrCancellation() {
        val controller = ActionCursorController()
        val failedId = controller.nextActionId()
        assertTrue(
            controller.emit(
                ActionCursorEvent(
                    actionId = failedId,
                    targetApp = "YouTube",
                    targetDescription = "Open YouTube",
                    actionType = "open_app",
                    state = CursorState.FAILED,
                    timestampMs = 1_000L
                )
            )
        )
        // Must NEVER show a fake click after the same action failed!
        assertFalse(
            controller.emit(
                ActionCursorEvent(
                    actionId = failedId,
                    targetApp = "YouTube",
                    targetDescription = "Fake click",
                    actionType = "open_app",
                    state = CursorState.CLICKING,
                    timestampMs = 1_050L
                )
            )
        )
    }

    @Test
    fun cursorSuppressesDuplicateRepeatedEventsInShortWindow() {
        val controller = ActionCursorController(duplicateWindowMs = 200L)
        val evt = ActionCursorEvent(
            actionId = 42L,
            targetApp = "Telegram",
            targetDescription = "Send",
            actionType = "tap",
            state = CursorState.CLICKING,
            timestampMs = 2_000L,
            screenX = 540f,
            screenY = 1_200f
        )
        assertTrue(controller.emit(evt))
        assertFalse(controller.emit(evt.copy(timestampMs = 2_100L)))
        assertTrue(controller.emit(evt.copy(timestampMs = 2_500L)))
    }

    @Test
    fun cursorRespectsDisabledAndReducedMotionPreferencesAndCleansUp() {
        val controller = ActionCursorController()
        val evt = ActionCursorEvent(
            targetApp = "Mirah AI",
            targetDescription = "Tap",
            actionType = "tap",
            state = CursorState.MOVING,
            timestampMs = 3_000L
        )
        assertFalse(controller.emit(evt, animationsEnabled = false, reducedMotion = false))
        assertEquals(CursorState.IDLE, controller.currentEventFlow.value.state)

        assertFalse(controller.emit(evt, animationsEnabled = true, reducedMotion = true))
        assertEquals(CursorState.IDLE, controller.currentEventFlow.value.state)

        assertTrue(controller.emit(evt, animationsEnabled = true, reducedMotion = false))
        assertEquals(CursorState.MOVING, controller.currentEventFlow.value.state)

        controller.clear()
        assertEquals(CursorState.IDLE, controller.currentEventFlow.value.state)
    }

    @Test
    fun cursorSanitizerRedactsSecretsAndHomeTransitionIsTracked() {
        val cleaned = ActionCursorSanitizer.cleanDescription("password=mySecretValue otp=123456")
        assertFalse(cleaned.contains("mySecretValue"))
        assertFalse(cleaned.contains("123456"))

        val controller = ActionCursorController()
        assertTrue(
            controller.emit(
                ActionCursorEvent(
                    targetApp = "Android Home",
                    targetDescription = "Home screen",
                    actionType = "press_key",
                    state = CursorState.EXECUTING,
                    isCrossAppTransition = true,
                    timestampMs = 4_000L
                )
            )
        )
        assertTrue(controller.currentEventFlow.value.isCrossAppTransition)
        assertEquals("Android Home", controller.currentEventFlow.value.targetApp)
    }
}
