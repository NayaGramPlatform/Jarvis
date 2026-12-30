package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.cursor.ActionCursorController
import org.nayagram.mirahai.cursor.ActionCursorEvent
import org.nayagram.mirahai.cursor.CursorState
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.live.PromptBuilder

class Phase13CursorAndHomePolishTest {

    @Test
    fun videoPlayAccuracyRulePresentAcrossAllThreePersonas() {
        AssistantPersona.entries.forEach { persona ->
            val prompt = PromptBuilder.build(userName = "Boss", language = "bn", persona = persona)
            assertTrue(prompt.contains("VIDEO PLAY ACCURACY"))
            assertTrue(prompt.contains("NEVER tap the Search icon"))
        }
    }

    @Test
    fun realButtonCoordinatesStayPinnedAndClearCleanlyAfterFailure() {
        val controller = ActionCursorController()
        val id = controller.nextActionId()
        assertTrue(
            controller.emit(
                ActionCursorEvent(
                    actionId = id,
                    targetApp = "YouTube",
                    targetDescription = "Play video",
                    actionType = "tap",
                    state = CursorState.CLICKING,
                    screenX = 540f,
                    screenY = 480f,
                    normalizedX = 0.5f,
                    normalizedY = 0.2f,
                    timestampMs = 1_000L
                )
            )
        )
        assertEquals(540f, controller.currentEventFlow.value.screenX!!, 0.1f)
        assertEquals(480f, controller.currentEventFlow.value.screenY!!, 0.1f)

        assertTrue(
            controller.emit(
                ActionCursorEvent(
                    actionId = id,
                    targetApp = "YouTube",
                    targetDescription = "Failed",
                    actionType = "tap",
                    state = CursorState.FAILED,
                    screenX = 540f,
                    screenY = 480f,
                    normalizedX = 0.5f,
                    normalizedY = 0.2f,
                    timestampMs = 1_200L
                )
            )
        )
        // Follow-up fake click on same failed action is strictly rejected.
        assertFalse(
            controller.emit(
                ActionCursorEvent(
                    actionId = id,
                    targetApp = "YouTube",
                    targetDescription = "Fake",
                    actionType = "tap",
                    state = CursorState.CLICKING,
                    timestampMs = 1_300L
                )
            )
        )
        controller.clear()
        assertEquals(CursorState.IDLE, controller.currentEventFlow.value.state)
    }
}
