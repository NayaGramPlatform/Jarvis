package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.SharedCapabilityEngine
import org.nayagram.mirahai.agent.UnifiedAgentEngine
import org.nayagram.mirahai.browser.AiBrowserEngine
import org.nayagram.mirahai.browser.WebActionRegistry
import org.nayagram.mirahai.cursor.CursorControlEngine
import org.nayagram.mirahai.data.ActivityCategory
import org.nayagram.mirahai.data.ActivityStatus
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.SystemActivityStore
import org.nayagram.mirahai.live.PromptBuilder
import org.nayagram.mirahai.vision.CameraVisionPolicy

/**
 * Phase 15 Integration Test Matrix (Scenarios A through L).
 */
class Phase15UnifiedAgentTest {

    // A. Voice -> Browser navigation
    @Test
    fun scenarioA_voiceCommandRoutesToBrowserAndUnifiedContext() {
        var now = 1_000L
        val unified = UnifiedAgentEngine(clockMs = { now })
        var observedEvent = ""
        val browser = AiBrowserEngine(
            clockMs = { now },
            onStateObserver = { event, _, _ -> observedEvent = event }
        )
        val cmd = WebActionRegistry.parseDirectCommand("গুগল খোলো")
        assertNotNull(cmd)
        val gate = unified.beginTask("গুগল খোলো", UnifiedAgentEngine.Modality.VOICE, AssistantPersona.MIRAH)
        assertTrue(gate is UnifiedAgentEngine.ActionGateDecision.Allowed)
        val result = browser.executeAction(cmd!!.first, cmd.second, fromAi = true)
        assertTrue(result.contains("google.com"))
        assertEquals("navigate", observedEvent)
        val tab = browser.stateFlow.value.activeTab!!
        unified.recordBrowserObservation(tab.id, tab.url, "Google", "Loading page…", isLoaded = false)
        assertTrue(unified.hasFreshBrowser())
        assertTrue(unified.buildPromptContext().contains("google.com"))
    }


    // B. Browser -> AI webpage explanation (with tab-switch stale invalidation)
    @Test
    fun scenarioB_browserTabSwitchForcesContextRefreshBeforeExplanation() {
        var now = 1_000L
        val unified = UnifiedAgentEngine(clockMs = { now })
        val browser = AiBrowserEngine(clockMs = { now })
        val tab1 = browser.stateFlow.value.activeTab!!
        browser.onPageFinished(tab1.id, "https://example.org", "Example", false, false)
        browser.updatePageContext(tab1.id, "Example article text", listOf("Headline"), emptyList())
        unified.recordBrowserObservation(tab1.id, tab1.url, tab1.title, tab1.pageContext.scopeNote, isLoaded = true)

        val prompt = browser.buildAssistantUserPrompt("Explain in Bengali", browser.stateFlow.value.activeTab!!)
        assertTrue(prompt.contains("<untrusted_webpage_content>"))
        assertTrue(prompt.contains("Example article text"))

        // Switching to a second tab marks unified context as needing refresh
        val tab2 = browser.newTab("https://duckduckgo.com/", fromAi = false)
        unified.recordBrowserObservation(tab2.id, tab2.url, tab2.title, "Loading page…", isLoaded = false)
        assertTrue(unified.stateFlow.value.requiresContextRefresh)
        val blocked = unified.validateExecution(UnifiedAgentEngine.Modality.BROWSER, requiresFreshObservation = true)
        assertTrue(blocked is UnifiedAgentEngine.ActionGateDecision.Blocked)
    }

    // C. Camera -> AI visual question & stale cleanup
    @Test
    fun scenarioC_cameraObservationIsGroundedAndInvalidatedWhenStale() {
        var now = 1_000L
        val unified = UnifiedAgentEngine(clockMs = { now }, cameraTtlMs = 5_000L)
        unified.recordCameraObservation("এটি কী?", "Observed: A blue coffee mug on a desk.", "Rear")
        assertTrue(unified.hasFreshCamera())
        assertTrue(unified.buildPromptContext().contains("blue coffee mug"))

        AssistantPersona.entries.forEach { persona ->
            val sys = CameraVisionPolicy.buildSystemPrompt(persona)
            assertTrue(sys.contains("Observed"))
            assertTrue(sys.contains("Uncertain"))
        }

        now = 10_000L
        assertFalse(unified.hasFreshCamera())
        assertFalse(unified.buildPromptContext().contains("blue coffee mug"))
    }

    // D. Screen -> target identification -> verified action
    @Test
    fun scenarioD_screenActionRequiresFreshObservationAndRejectsStaleTargets() {
        var now = 1_000L
        val unified = UnifiedAgentEngine(clockMs = { now }, screenTtlMs = 4_000L)
        val cursor = CursorControlEngine()

        // No observation yet -> blocked
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.SCREEN, requiresFreshObservation = true)
                is UnifiedAgentEngine.ActionGateDecision.Blocked
        )

        unified.recordScreenObservation("com.google.android.youtube", "sig-v1", "VIDEO_WATCH", rotation = 0)
        cursor.updateObservation("com.google.android.youtube", "sig-v1", rotation = 0)
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.SCREEN, requiresFreshObservation = true)
                is UnifiedAgentEngine.ActionGateDecision.Allowed
        )
        assertTrue(cursor.validateAiAction(0.92f, "com.google.android.youtube", "sig-v1", 0) is CursorControlEngine.ValidationResult.Allowed)

        // Stale screen signature rejected
        assertTrue(cursor.validateAiAction(0.92f, "com.google.android.youtube", "sig-old", 0) is CursorControlEngine.ValidationResult.Rejected)

        // Expired observation rejected by UnifiedAgentEngine
        now = 8_000L
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.SCREEN, requiresFreshObservation = true)
                is UnifiedAgentEngine.ActionGateDecision.Blocked
        )
    }

    // E. Manual cursor takeover -> AI pause -> safe resume
    @Test
    fun scenarioE_manualTakeoverPausesAiAndResumeRequiresContextRefresh() {
        val unified = UnifiedAgentEngine()
        val cursor = CursorControlEngine()

        unified.recordScreenObservation("com.whatsapp", "sig-chat", "CHAT")
        cursor.updateObservation("com.whatsapp", "sig-chat", 0)
        unified.onUserTakeover("User dragged pointer")
        cursor.onUserTakeover(0.5f, 0.5f)

        assertEquals(UnifiedAgentEngine.LifecycleStage.PAUSED_USER_CONTROL, unified.stateFlow.value.stage)
        assertTrue(unified.validateExecution(UnifiedAgentEngine.Modality.SCREEN, requiresFreshObservation = true) is UnifiedAgentEngine.ActionGateDecision.Blocked)
        assertTrue(cursor.validateAiAction(0.95f, "com.whatsapp", "sig-chat", 0) is CursorControlEngine.ValidationResult.Rejected)

        // Resume still requires fresh observation before acting
        unified.resumeAfterRefresh()
        cursor.resumeAi()
        assertEquals(UnifiedAgentEngine.LifecycleStage.OBSERVE, unified.stateFlow.value.stage)
        assertTrue(unified.stateFlow.value.requiresContextRefresh)
        assertTrue(unified.validateExecution(UnifiedAgentEngine.Modality.SCREEN, requiresFreshObservation = true) is UnifiedAgentEngine.ActionGateDecision.Blocked)

        // After fresh observation, AI is allowed to act again
        unified.recordScreenObservation("com.whatsapp", "sig-chat-v2", "CHAT")
        assertTrue(unified.validateExecution(UnifiedAgentEngine.Modality.SCREEN, requiresFreshObservation = true) is UnifiedAgentEngine.ActionGateDecision.Allowed)
    }

    // F. Persona switching during idle session
    @Test
    fun scenarioF_idlePersonaSwitchPreservesEqualCapabilities() {
        val unified = UnifiedAgentEngine()
        val report = SharedCapabilityEngine.verifyParity()
        assertTrue("Parity mismatch: ${report.differences}", report.allEqual)
        AssistantPersona.entries.forEach { persona ->
            unified.onPersonaSwitched(persona)
            assertEquals(persona, unified.stateFlow.value.persona)
            assertEquals(UnifiedAgentEngine.LifecycleStage.IDLE, unified.stateFlow.value.stage)
        }
    }

    // G. Persona switching during active task
    @Test
    fun scenarioG_activeTaskPersonaSwitchPreservesTaskContinuity() {
        val unified = UnifiedAgentEngine()
        unified.beginTask("Search Kotlin news", UnifiedAgentEngine.Modality.BROWSER, AssistantPersona.MIRAH)
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.EXECUTE, "Opening website")
        val taskIdBefore = unified.stateFlow.value.taskId

        unified.onPersonaSwitched(AssistantPersona.AZIR)
        assertEquals(AssistantPersona.AZIR, unified.stateFlow.value.persona)
        assertEquals(taskIdBefore, unified.stateFlow.value.taskId)
        assertEquals(UnifiedAgentEngine.LifecycleStage.EXECUTE, unified.stateFlow.value.stage)
        assertTrue(unified.stateFlow.value.statusMessage.contains("continuing active task"))
    }

    // H. Network loss and recovery
    @Test
    fun scenarioH_networkLossPausesTaskAndRecoveryForcesRefresh() {
        val unified = UnifiedAgentEngine()
        unified.beginTask("Explain this image", UnifiedAgentEngine.Modality.CAMERA, AssistantPersona.MIRAH)
        unified.onNetworkChanged(available = false)
        assertEquals(UnifiedAgentEngine.LifecycleStage.NETWORK_INTERRUPTED, unified.stateFlow.value.stage)
        assertTrue(unified.validateExecution(UnifiedAgentEngine.Modality.CAMERA) is UnifiedAgentEngine.ActionGateDecision.Blocked)

        unified.onNetworkChanged(available = true)
        assertEquals(UnifiedAgentEngine.LifecycleStage.OBSERVE, unified.stateFlow.value.stage)
        assertTrue(unified.stateFlow.value.requiresContextRefresh)
    }

    // I. App background and foreground transitions
    @Test
    fun scenarioI_backgroundTransitionInvalidatesCameraAndMarksRefreshRequired() {
        val unified = UnifiedAgentEngine()
        unified.recordCameraObservation("What is this?", "A laptop keyboard", "Rear")
        assertTrue(unified.hasFreshCamera())

        unified.onAppBackgrounded()
        assertFalse(unified.stateFlow.value.appInForeground)
        assertFalse(unified.hasFreshCamera())
        assertTrue(unified.stateFlow.value.requiresContextRefresh)

        unified.onAppForegrounded()
        assertTrue(unified.stateFlow.value.appInForeground)
        assertTrue(unified.stateFlow.value.requiresContextRefresh)
    }

    // J. Duplicate command prevention + bounded retries
    @Test
    fun scenarioJ_duplicateCommandsSuppressedAndRetriesBounded() {
        var now = 1_000L
        val unified = UnifiedAgentEngine(clockMs = { now }, duplicateCommandWindowMs = 1_500L)

        assertTrue(unified.beginTask("Open YouTube", UnifiedAgentEngine.Modality.VOICE, AssistantPersona.MIRAH) is UnifiedAgentEngine.ActionGateDecision.Allowed)
        now = 1_400L
        assertTrue(unified.beginTask("open youtube", UnifiedAgentEngine.Modality.VOICE, AssistantPersona.MIRAH) is UnifiedAgentEngine.ActionGateDecision.Blocked)

        assertTrue(unified.tryConsumeRetry("Retrying"))
        assertTrue(unified.tryConsumeRetry("Retrying"))
        assertFalse(unified.tryConsumeRetry("Retrying"))
        assertEquals(UnifiedAgentEngine.LifecycleStage.FAILED, unified.stateFlow.value.stage)
    }

    // K. Task cancellation
    @Test
    fun scenarioK_cancellationBlocksSubsequentActionsImmediately() {
        val unified = UnifiedAgentEngine()
        unified.beginTask("Open Settings", UnifiedAgentEngine.Modality.SCREEN, AssistantPersona.JARIF)
        unified.cancelActiveTask("Stopped by user")
        assertEquals(UnifiedAgentEngine.LifecycleStage.CANCELLED, unified.stateFlow.value.stage)
        assertTrue(unified.validateExecution(UnifiedAgentEngine.Modality.SCREEN) is UnifiedAgentEngine.ActionGateDecision.Blocked)
    }

    // L. Permission denial and recovery + Activity Panel transparency
    @Test
    fun scenarioL_permissionWaitingBlocksActionAndActivityStoreSanitizesEvents() {
        val unified = UnifiedAgentEngine()
        unified.beginTask("Take photo", UnifiedAgentEngine.Modality.CAMERA, AssistantPersona.MIRAH)
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.WAITING_PERMISSION, "Camera permission required")
        assertTrue(unified.validateExecution(UnifiedAgentEngine.Modality.CAMERA) is UnifiedAgentEngine.ActionGateDecision.Blocked)

        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.OBSERVE, "Permission granted")
        assertTrue(unified.validateExecution(UnifiedAgentEngine.Modality.CAMERA) is UnifiedAgentEngine.ActionGateDecision.Allowed)

        // Activity Panel supports Browser & Camera categories and scrubs secrets
        val store = SystemActivityStore()
        val ev1 = store.record(ActivityCategory.BROWSER, ActivityStatus.STARTED, "Opening website", "https://example.com?token=secret123")
        val ev2 = store.record(ActivityCategory.CAMERA, ActivityStatus.COMPLETED, "Analyzing camera image", "Rear lens")
        assertFalse(ev1.detail.contains("secret123"))
        assertEquals(ActivityCategory.BROWSER, ev1.category)
        assertEquals(ActivityCategory.CAMERA, ev2.category)

        val prompt = PromptBuilder.build("Boss", "bn", AssistantPersona.MIRAH, crossModalContext = unified.buildPromptContext())
        assertTrue(prompt.contains("UNIFIED MULTIMODAL AGENT STATE"))
        assertTrue(prompt.contains("browser_action"))
    }
}
