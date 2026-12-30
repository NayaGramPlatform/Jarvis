package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.AndroidActionRegistry
import org.nayagram.mirahai.agent.SharedCapabilityEngine
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.PlaybackState
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.ResolutionStatus
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.ScreenElementSummary
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.ScreenType
import org.nayagram.mirahai.intelligence.TaskOrchestrator
import org.nayagram.mirahai.intelligence.TaskOrchestrator.IntentKind
import org.nayagram.mirahai.intelligence.TaskOrchestrator.TaskState
import org.nayagram.mirahai.live.PromptBuilder

class Phase12TaskOrchestrationTest {

    private fun el(
        index: Int,
        label: String,
        role: String = "button",
        position: String = "mid-center",
        topPx: Int = 500,
        bottomPx: Int = 620,
        isClickable: Boolean = true,
        isEditable: Boolean = false,
        isEnabled: Boolean = true
    ) = ScreenElementSummary(
        index = index,
        role = role,
        label = label,
        position = position,
        topPx = topPx,
        bottomPx = bottomPx,
        leftPx = 40,
        rightPx = 1040,
        isClickable = isClickable,
        isEditable = isEditable,
        isEnabled = isEnabled
    )

    @Test
    fun volatileVideoTimersNormalizeAndCommentTargetRebindsSafely() {
        // Real fix for VID_20261230_110806 (01:10-01:30): playing video ticks 39:44 -> 39:45 -> 39:46!
        assertEquals(
            TaskOrchestrator.normalizeVolatileLabel("39:44 / 1:02:46"),
            TaskOrchestrator.normalizeVolatileLabel("39:45 / 1:02:46")
        )
        assertEquals(
            TaskOrchestrator.normalizeVolatileLabel("73K views • 14 hours ago"),
            TaskOrchestrator.normalizeVolatileLabel("74K views • 15 hours ago")
        )

        val currentElements = listOf(
            el(1, "Pause video", position = "top-center", topPx = 120, bottomPx = 220),
            el(2, "Add a comment...", role = "input", position = "bottom-center", topPx = 2100, bottomPx = 2220, isEditable = true)
        )
        val rebound = TaskOrchestrator.rebindTargetIfStable(
            prevRole = "input",
            prevLabel = "Add a comment...",
            prevCenterY = 2150,
            prevEditable = true,
            prevPassword = false,
            currentElements = currentElements
        )
        assertNotNull(rebound)
        assertEquals(2, rebound!!.index)
        assertEquals("Add a comment...", rebound.label)

        // Password fields must never silently rebind.
        assertNull(
            TaskOrchestrator.rebindTargetIfStable(
                prevRole = "input",
                prevLabel = "Password",
                prevCenterY = 800,
                prevEditable = true,
                prevPassword = true,
                currentElements = listOf(el(1, "Password", role = "input", topPx = 740, bottomPx = 860, isEditable = true))
            )
        )
    }

    @Test
    fun scenarios1And2_playVideoAndIdentifyAfterScrolling() {
        val orch = TaskOrchestrator()
        val task = orch.startTask("YouTube-এ গিয়ে স্ক্রিনে থাকা ভিডিওটি চালাও", AssistantPersona.MIRAH, targetApp = "YouTube")
        assertEquals(IntentKind.PLAY_SCREEN_VIDEO, task.intent)
        assertEquals(TaskState.UNDERSTANDING, task.state)

        val playingCtx = ScreenIntelligenceEngine.analyze(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            title = "YouTube",
            elements = listOf(
                el(1, "হযরত ইউনুস (আ.) অন্ধকারে আলোর ডাক", role = "text", isClickable = false),
                el(2, "Pause video", position = "top-center"),
                el(3, "Subscribe", position = "mid-right")
            ),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = true
        )
        val afterObs = orch.recordObservation(playingCtx, "sig_playing")!!
        assertEquals(TaskState.OBSERVING, afterObs.state)
        assertTrue(afterObs.steps.first { it.id == "verify_playback" }.verified)
        assertEquals("The video is already playing.", orch.buildGuidanceHint(playingCtx))
    }

    @Test
    fun scenario4_commentWorkflowGivesDirectTapHintInsteadOfScrolling() {
        val orch = TaskOrchestrator()
        orch.startTask("এই ভিডিওতে কমেন্ট করো", AssistantPersona.MIRAH, targetApp = "YouTube")

        val playerWithBtn = ScreenIntelligenceEngine.analyze(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            title = "YouTube",
            elements = listOf(
                el(1, "হযরত ইউনুস (আ.)", role = "text", isClickable = false),
                el(2, "Pause video", position = "top-center"),
                el(3, "Subscribe", position = "mid-right"),
                el(4, "Comments 69", position = "mid-left")
            ),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = true
        )
        val hint1 = orch.buildGuidanceHint(playerWithBtn)
        assertTrue("Expected direct Comments button hint, got: $hint1", hint1.contains("[4]"))
        assertTrue(hint1.contains("DO NOT scroll"))

        val commentOpen = ScreenIntelligenceEngine.analyze(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            title = "YouTube",
            elements = listOf(
                el(1, "Comments", role = "text", isClickable = false),
                el(2, "Add a comment...", role = "input", position = "bottom-center", isEditable = true)
            ),
            keyboardOpen = true,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = true
        )
        assertEquals(ScreenType.COMMENT_PANEL, commentOpen.currentScreen)
        val hint2 = orch.buildGuidanceHint(commentOpen)
        assertTrue("Expected direct comment input hint, got: $hint2", hint2.contains("[2]"))
        assertTrue(hint2.contains("DO NOT scroll"))

        // If the model scrolled once without finding Comments, stop scrolling down related videos!
        orch.recordScroll()
        val playerNoBtn = ScreenIntelligenceEngine.analyze(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            title = "YouTube",
            elements = listOf(
                el(1, "Related video 1"),
                el(2, "Subscribe")
            ),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = true,
            scrollableBelow = true
        )
        assertTrue(orch.buildGuidanceHint(playerNoBtn).contains("Stop scrolling"))
    }

    @Test
    fun scenarios5To7_telegramMessageRecipientResolutionAndAmbiguity() {
        val orch = TaskOrchestrator()
        orch.startTask("Telegram-এ ইব্রাহিম ভাইকে মেসেজ দাও", AssistantPersona.JARIF, targetApp = "Telegram", targetIdentity = "ইব্রাহিম ভাই")

        val singleMatchCtx = ScreenIntelligenceEngine.analyze(
            packageName = "org.nayagram.messenger",
            appName = "NayaGram",
            title = "NayaGram",
            elements = listOf(
                el(1, "ibrahim\nহ্যালো ভাই", position = "mid-left"),
                el(2, "Chats", position = "bottom-left")
            ),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = true
        )
        val hint = orch.buildGuidanceHint(singleMatchCtx)
        assertTrue(hint.contains("ibrahim") && hint.contains("[1]"))

        val ambiguousCtx = ScreenIntelligenceEngine.analyze(
            packageName = "org.telegram.messenger",
            appName = "Telegram",
            title = "Telegram",
            elements = listOf(
                el(1, "Ibrahim Khan", position = "top-left"),
                el(2, "Ibrahim Mia", position = "mid-left"),
                el(3, "Chats", position = "bottom-left")
            ),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = true
        )
        val ambHint = orch.buildGuidanceHint(ambiguousCtx)
        assertTrue(ambHint.contains("Ambiguous recipient"))
    }

    @Test
    fun scenarios8To12_unavailableScreenRecoveryCancelDuplicatePreventionAndStateMachine() {
        val orch = TaskOrchestrator()
        assertTrue(orch.buildGuidanceHint(null).contains("unavailable"))

        orch.startTask("Open Telegram and message Ibrahim", AssistantPersona.AZIR, targetApp = "Telegram", targetIdentity = "Ibrahim")
        assertTrue(orch.canExecuteAction("send:ibrahim:hi", consequential = true))
        orch.markActionExecuted("send:ibrahim:hi", consequential = true)
        assertFalse("Duplicate consequential action MUST be blocked", orch.canExecuteAction("send:ibrahim:hi", consequential = true))

        // Recovery after switching app preserves intent & skips already-open app step.
        val msgCtx = ScreenIntelligenceEngine.analyze(
            packageName = "org.nayagram.messenger",
            appName = "NayaGram",
            title = "Ibrahim",
            elements = listOf(
                el(1, "Message", role = "input", position = "bottom-center", isEditable = true),
                el(2, "Send", position = "bottom-right")
            ),
            keyboardOpen = true,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = false
        )
        val recoveryMsg = orch.recoverFromInterruption(msgCtx, "sig_chat_open")
        assertTrue(recoveryMsg.contains("Recovered task"))
        val cur = orch.current()!!
        assertTrue(cur.steps.first { it.id == "open_app" }.verified)
        assertTrue(cur.steps.first { it.id == "open_chat" }.verified)

        // Cancel halts task cleanly and blocks further actions.
        val cancelled = orch.cancel("User said stop")!!
        assertEquals(TaskState.CANCELLED, cancelled.state)
        assertFalse(orch.canExecuteAction("any_next_step", consequential = false))
    }

    @Test
    fun allThreePersonasShareOrchestrationRulesAndExactToolParity() {
        val report = SharedCapabilityEngine.verifyParity()
        assertTrue("Expected equal capability parity: ${report.differences}", report.allEqual)
        val expectedTools = AndroidActionRegistry.allNames()
        AssistantPersona.entries.forEach { persona ->
            assertEquals(expectedTools, SharedCapabilityEngine.resolveFor(persona).eligibleToolNames)
            val orch = TaskOrchestrator()
            val t = orch.startTask("কমেন্ট করো", persona = persona)
            assertEquals(IntentKind.COMMENT_ON_CURRENT_VIDEO, t.intent)

            val prompt = PromptBuilder.build(userName = "Boss", language = "bn", persona = persona)
            assertTrue(prompt.contains("PHASE 12"))
            assertTrue(prompt.contains("NO UNREQUESTED SCROLLING ON YOUTUBE"))
            assertTrue(prompt.contains("REAL YOUTUBE COMMENT FLOW"))
            assertTrue(prompt.contains("CHECK FOREGROUND APP FIRST"))
            assertTrue(prompt.contains("NEVER CONFUSE OPENING A SCREEN WITH COMPLETING THE TASK"))
        }
    }
}
