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
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.ConfidenceLevel
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.OpenPanel
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.PlaybackState
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.ResolutionStatus
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.ScreenElementSummary
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.ScreenType
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.ScrollState
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine.WindowCandidate
import org.nayagram.mirahai.intelligence.TaskContextManager
import org.nayagram.mirahai.live.PromptBuilder

class Phase11ScreenIntelligenceTest {

    private fun el(
        index: Int,
        label: String,
        role: String = "button",
        position: String = "mid-center",
        topPx: Int = 500,
        bottomPx: Int = 620,
        isClickable: Boolean = true,
        isEditable: Boolean = false,
        isSelected: Boolean = false,
        isFocused: Boolean = false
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
        isSelected = isSelected,
        isFocused = isFocused
    )

    @Test
    fun scenarioA_identifiesCurrentYouTubeVideoPlayerAndAlreadyPlaying() {
        val ctx = ScreenIntelligenceEngine.analyze(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            title = "YouTube",
            elements = listOf(
                el(1, "হযরত ইউনুস (আ.) অন্ধকারে আলোর ডাক", role = "text", position = "mid-left", isClickable = false),
                el(2, "Pause video", position = "top-center"),
                el(3, "Subscribe", position = "mid-right"),
                el(4, "Like this video", position = "mid-left"),
                el(5, "Comments", position = "bottom-center")
            ),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = true
        )
        assertEquals(ScreenType.VIDEO_PLAYER, ctx.currentScreen)
        assertEquals(PlaybackState.PLAYING, ctx.playbackState)
        assertEquals(ConfidenceLevel.HIGH, ctx.confidence)

        val resolved = ScreenIntelligenceEngine.resolveVideoTarget(ctx)
        assertEquals(ResolutionStatus.ALREADY_PLAYING, resolved.status)
        assertEquals("হযরত ইউনুস (আ.) অন্ধকারে আলোর ডাক", resolved.candidate?.title)
    }

    @Test
    fun scenarioB_separatesFloatingYouTubePipFromNayaGramAndFeedCards() {
        // Real bug from live Video 2: YouTube PiP window floats on top of NayaGram (Telegram fork).
        val selection = ScreenIntelligenceEngine.selectPrimaryWindow(
            windows = listOf(
                WindowCandidate(
                    id = 10,
                    packageName = "org.nayagram.messenger",
                    isApplicationType = true,
                    isPipOrFloating = false,
                    areaPx = 1080L * 2340L,
                    layer = 1,
                    label = "NayaGram"
                ),
                WindowCandidate(
                    id = 20,
                    packageName = "com.google.android.youtube",
                    isApplicationType = true,
                    isPipOrFloating = true,
                    areaPx = 480L * 270L,
                    layer = 5,
                    label = "YouTube"
                )
            ),
            ownPackageName = "org.nayagram.mirahai"
        )
        assertEquals(10, selection.primaryWindowId)
        assertEquals("org.nayagram.messenger", selection.primaryPackage)
        assertTrue(selection.pipOverlayDetected)
        assertEquals("com.google.android.youtube", selection.pipOverlayPackage)

        // Real bug from live Video 1: YouTube Home feed + floating PiP must NOT conflate titles.
        val feedCtx = ScreenIntelligenceEngine.analyze(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            title = "YouTube",
            elements = listOf(
                el(1, "Isha Ai Full Tutorial! Jarvis Bnao!", position = "top-center"),
                el(2, "দ্বীন থেকে ছিটকে যাওয়া থেকে ফিরে আসার গল্প", position = "mid-center")
            ),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = true,
            pipOverlayDetected = true,
            pipOverlayPackage = "com.google.android.youtube",
            pipOverlayLabel = "হযরত ইউনুস (আ.)"
        )
        assertEquals(ScreenType.VIDEO_FEED, feedCtx.currentScreen)
        assertEquals(PlaybackState.PIP_OVERLAY, feedCtx.playbackState)
        assertTrue(OpenPanel.PIP_MINI_PLAYER in feedCtx.openPanels)

        val generalRes = ScreenIntelligenceEngine.resolveVideoTarget(feedCtx)
        assertEquals(ResolutionStatus.AMBIGUOUS, generalRes.status)
        assertTrue(generalRes.reason.contains("floating PiP"))

        val pipRes = ScreenIntelligenceEngine.resolveVideoTarget(feedCtx, userHint = "ছোট ভিডিওটা")
        assertEquals(ResolutionStatus.RESOLVED, pipRes.status)
        assertTrue(pipRes.candidate?.isPipOrMiniPlayer == true)
    }

    @Test
    fun scenarioC_detectsYouTubeCommentContextWithoutSearching() {
        val ctx = ScreenIntelligenceEngine.analyze(
            packageName = "com.google.android.youtube",
            appName = "YouTube",
            title = "YouTube",
            elements = listOf(
                el(1, "Alor Poth Inspirational Lecture", role = "text", position = "mid-left", isClickable = false),
                el(2, "Comments 1.2K", position = "mid-left"),
                el(3, "Add a comment...", role = "input", position = "bottom-center", isEditable = true),
                el(4, "Pause", position = "top-center")
            ),
            keyboardOpen = true,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = true
        )
        assertEquals(ScreenType.COMMENT_PANEL, ctx.currentScreen)
        assertTrue(OpenPanel.COMMENTS in ctx.openPanels)
        assertTrue(OpenPanel.KEYBOARD in ctx.openPanels)
        assertTrue(ScreenIntelligenceEngine.isCommentContext(ctx))
    }

    @Test
    fun scenarioD_scrollTransitionsInvalidateStaleTargetsAndTrackEdges() {
        val scrolled = ScreenIntelligenceEngine.detectScrollChange(
            previousSignature = "sig_before",
            newSignature = "sig_after",
            direction = "down",
            scrollableAbove = true,
            scrollableBelow = true
        )
        assertTrue(scrolled.screenChanged)
        assertTrue(scrolled.invalidatedPriorTargets)
        assertEquals(ScrollState.SETTLED, scrolled.scrollState)

        val atTop = ScreenIntelligenceEngine.detectScrollChange(
            previousSignature = "sig_same",
            newSignature = "sig_same",
            direction = "up",
            scrollableAbove = false,
            scrollableBelow = true
        )
        assertFalse(atTop.screenChanged)
        assertEquals(ScrollState.AT_TOP, atTop.scrollState)

        val atBottom = ScreenIntelligenceEngine.detectScrollChange(
            previousSignature = "sig_same",
            newSignature = "sig_same",
            direction = "down",
            scrollableAbove = true,
            scrollableBelow = false
        )
        assertEquals(ScrollState.AT_BOTTOM, atBottom.scrollState)
    }

    @Test
    fun scenarioE_resolvesVisibleNayaGramRecipientWithBengaliHonorific() {
        // Real bug from live Video 2: user said "ইব্রাহিম ভাইকে মেসেজ দাও" while "ibrahim" was ON SCREEN!
        val ctx = ScreenIntelligenceEngine.analyze(
            packageName = "org.nayagram.messenger",
            appName = "NayaGram",
            title = "NayaGram",
            elements = listOf(
                el(1, "SourceBd", position = "top-left"),
                el(2, "ibrahim\nএতদিন লেখার কোনো যুক্তি নেই।", position = "mid-left"),
                el(3, "Qalbe Salim", position = "mid-left"),
                el(4, "Chats", position = "bottom-left"),
                el(5, "Contacts", position = "bottom-center"),
                el(6, "Settings", position = "bottom-right")
            ),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = true,
            scrollableBelow = true,
            pipOverlayDetected = true,
            pipOverlayPackage = "com.google.android.youtube",
            pipOverlayLabel = "YouTube"
        )
        assertEquals(ScreenType.CHAT_LIST, ctx.currentScreen)
        assertTrue(ScreenIntelligenceEngine.isTelegramFamilyApp(ctx.packageName, ctx.foregroundApp))
        assertTrue(ctx.pipOverlayDetected)

        assertEquals("ইব্রাহিম", ScreenIntelligenceEngine.stripHonorifics("ইব্রাহিম ভাই"))
        assertEquals("ibrahim", ScreenIntelligenceEngine.stripHonorifics("Ibrahim bhai"))

        val res = ScreenIntelligenceEngine.resolveVisibleRecipient(ctx, "ইব্রাহিম ভাই")
        assertEquals(ResolutionStatus.RESOLVED, res.status)
        assertNotNull(res.candidate)
        assertEquals(2, res.candidate?.index)
        assertEquals("ibrahim", res.candidate?.displayName)
    }

    @Test
    fun scenarioF_asksClarificationWhenTwoVisibleRecipientsMatch() {
        val ctx = ScreenIntelligenceEngine.analyze(
            packageName = "org.telegram.messenger",
            appName = "Telegram",
            title = "Telegram",
            elements = listOf(
                el(1, "Ibrahim Khan", position = "top-left"),
                el(2, "Ibrahim Hossain", position = "mid-left"),
                el(3, "Chats", position = "bottom-left")
            ),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = true
        )
        val res = ScreenIntelligenceEngine.resolveVisibleRecipient(ctx, "ইব্রাহিম ভাই")
        assertEquals(ResolutionStatus.AMBIGUOUS, res.status)
        assertEquals(2, res.alternatives.size)
    }

    @Test
    fun scenarioG_unknownScreenAndHonestErrorExplanations() {
        val unknown = ScreenIntelligenceEngine.analyze(
            packageName = "",
            appName = "",
            title = "",
            elements = emptyList(),
            keyboardOpen = false,
            hasProgressBar = false,
            scrollableAbove = false,
            scrollableBelow = false
        )
        assertEquals(ScreenType.UNKNOWN, unknown.currentScreen)
        assertEquals(ConfidenceLevel.UNKNOWN, unknown.confidence)

        assertTrue(ScreenIntelligenceEngine.explainError("ambiguous_video").contains("cannot reliably identify"))
        assertEquals("The video is already playing.", ScreenIntelligenceEngine.explainError("already_playing"))
        assertTrue(ScreenIntelligenceEngine.explainError("two_contacts").contains("two matching contacts"))
        assertTrue(ScreenIntelligenceEngine.explainError("chat_open_not_sent").contains("has not been sent"))
        assertTrue(ScreenIntelligenceEngine.explainError("screen_changed").contains("refreshing context"))
        assertTrue(ScreenIntelligenceEngine.explainError("accessibility_disabled").contains("turned off"))
    }

    @Test
    fun taskContextManagerPreservesIntentRedactsSecretsAndExpires() {
        var now = 10_000L
        val manager = TaskContextManager(defaultTtlMs = 60_000L, clockMs = { now })
        manager.startTask(
            originalRequest = "Message Ibrahim password=secret123",
            targetApp = "NayaGram",
            targetIdentity = "ibrahim",
            currentAction = "scroll",
            remainingSteps = listOf("open_chat", "type_text", "send")
        )
        val active = manager.current()
        assertNotNull(active)
        assertFalse(active!!.originalRequest.contains("secret123"))

        manager.recordStep("scroll", verifiedScreen = "NayaGram:CHAT_LIST+PIP")
        val summary = manager.summaryForPrompt()
        assertTrue(summary.contains("app=NayaGram"))
        assertTrue(summary.contains("target=ibrahim"))

        // Advance past TTL -> task expires cleanly.
        now += 70_000L
        assertNull(manager.current())
        assertEquals("", manager.summaryForPrompt())
    }

    @Test
    fun allThreePersonasShareScreenIntelligenceRulesAndExactToolParity() {
        val report = SharedCapabilityEngine.verifyParity()
        assertTrue("Expected equal capabilities: ${report.differences}", report.allEqual)
        val expectedTools = AndroidActionRegistry.allNames()
        AssistantPersona.entries.forEach { persona ->
            assertEquals(expectedTools, SharedCapabilityEngine.resolveFor(persona).eligibleToolNames)
            val prompt = PromptBuilder.build(userName = "Boss", language = "bn", persona = persona)
            assertTrue(prompt.contains("SCREEN INTELLIGENCE & CONTEXT RULES"))
            assertTrue(prompt.contains("FLOATING PiP SEPARATION"))
            assertTrue(prompt.contains("YOUTUBE COMMENT CONTEXT"))
            assertTrue(prompt.contains("ON-SCREEN MESSAGING RECIPIENT"))
            assertTrue(prompt.contains("SCROLL-AWARE REFRESH"))
            assertTrue(prompt.contains("visible_chat_rows"))
        }
    }
}
