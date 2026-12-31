package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.UnifiedAgentEngine
import org.nayagram.mirahai.browser.AiBrowserEngine
import org.nayagram.mirahai.browser.BrowserControlStatus
import org.nayagram.mirahai.browser.BrowserSecurityPolicy
import org.nayagram.mirahai.browser.PendingFormConfirmation
import org.nayagram.mirahai.data.AssistantPersona

/**
 * Pure JVM unit tests for Phase 17 maintenance wiring contracts:
 * - Voice, Browser, and Camera beginTask() / transitionStage() lifecycles
 * - PendingFormConfirmation state, observer events, and URL validation safety
 * - Connectivity pause/recovery transitions across active modalities
 *
 * NOTE: These are automated JVM unit tests only. Physical-device checks
 * (live ConnectivityManager callback, WebView UI strip rendering, CameraX
 * permission dialog, and real microphone routing) remain separately tracked.
 */
class Phase17MaintenanceTest {

    @Test
    fun browserFormConfirmation_emitsObserverEventsAndValidatesTargetScheme() {
        val events = mutableListOf<Triple<String, String, String>>()
        val engine = AiBrowserEngine(
            onStateObserver = { ev, detail, tabId -> events.add(Triple(ev, detail, tabId)) }
        )
        val req = PendingFormConfirmation(
            actionLabel = "Confirm form submit?",
            summary = "Send feedback to example.com",
            targetUrl = "https://example.com/submit"
        )
        engine.setPendingFormConfirmation(req)
        assertNotNull(engine.stateFlow.value.pendingFormConfirmation)
        assertEquals(BrowserControlStatus.AI_WAITING_FOR_USER, engine.stateFlow.value.controlStatus)
        assertTrue(events.any { it.first == "form_confirm" })
        assertEquals(
            BrowserSecurityPolicy.NavigationDecision.ALLOW_IN_APP,
            BrowserSecurityPolicy.classifyNavigation(req.targetUrl)
        )

        engine.setPendingFormConfirmation(null)
        assertNull(engine.stateFlow.value.pendingFormConfirmation)
        assertEquals(BrowserControlStatus.USER_CONTROLLED, engine.stateFlow.value.controlStatus)
        assertTrue(events.any { it.first == "form_cleared" })

        // Unsafe target schemes must never be allowed in-app from a form confirmation.
        assertEquals(
            BrowserSecurityPolicy.NavigationDecision.BLOCK,
            BrowserSecurityPolicy.classifyNavigation("javascript:alert(1)")
        )
        assertEquals(
            BrowserSecurityPolicy.NavigationDecision.BLOCK,
            BrowserSecurityPolicy.classifyNavigation("file:///etc/passwd")
        )
    }

    @Test
    fun voiceLifecycle_transitionsCleanlyAndRespectsManualPause() {
        val unified = UnifiedAgentEngine()
        val started = unified.beginTask(
            request = "Live voice session",
            modality = UnifiedAgentEngine.Modality.VOICE,
            persona = AssistantPersona.MIRAH,
            allowDuplicate = true
        )
        assertTrue(started is UnifiedAgentEngine.ActionGateDecision.Allowed)
        assertEquals(UnifiedAgentEngine.LifecycleStage.UNDERSTAND, unified.stateFlow.value.stage)

        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.OBSERVE, "Listening for voice command")
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.PLAN, "Understanding voice request")
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.EXECUTE, "Responding by voice")
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.COMPLETED, "Voice session ended")

        val history = unified.stateFlow.value.stageHistory
        assertEquals(UnifiedAgentEngine.LifecycleStage.COMPLETED, unified.stateFlow.value.stage)
        assertTrue(history.contains(UnifiedAgentEngine.LifecycleStage.OBSERVE))
        assertTrue(history.contains(UnifiedAgentEngine.LifecycleStage.PLAN))
        assertTrue(history.contains(UnifiedAgentEngine.LifecycleStage.EXECUTE))

        // Manual takeover immediately blocks browser/screen actions.
        unified.onUserTakeover("User took control")
        assertEquals(UnifiedAgentEngine.LifecycleStage.PAUSED_USER_CONTROL, unified.stateFlow.value.stage)
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.BROWSER)
                is UnifiedAgentEngine.ActionGateDecision.Blocked
        )
    }

    @Test
    fun browserAndCameraLifecycles_handleConfirmationPermissionAndNetworkLoss() {
        val unified = UnifiedAgentEngine()

        // Browser workflow: begin -> EXECUTE -> WAITING_CONFIRMATION -> COMPLETED
        unified.beginTask("Open example.com", UnifiedAgentEngine.Modality.BROWSER, AssistantPersona.JARIF, allowDuplicate = true)
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.EXECUTE, "Loading example.com")
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.WAITING_CONFIRMATION, "Confirm form action")
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.BROWSER)
                is UnifiedAgentEngine.ActionGateDecision.Blocked
        )
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.OBSERVE, "Form confirmation cleared")
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.VERIFY, "Webpage summary ready")
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.COMPLETED, "Summary ready")
        assertEquals(UnifiedAgentEngine.LifecycleStage.COMPLETED, unified.stateFlow.value.stage)

        // Camera workflow: begin -> WAITING_PERMISSION -> EXECUTE -> VERIFY -> COMPLETED
        unified.beginTask("Analyze camera snapshot", UnifiedAgentEngine.Modality.CAMERA, AssistantPersona.AZIR, allowDuplicate = true)
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.WAITING_PERMISSION, "Camera permission required")
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.CAMERA)
                is UnifiedAgentEngine.ActionGateDecision.Blocked
        )
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.OBSERVE, "Camera permission granted")
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.EXECUTE, "Rear lens")
        unified.onNetworkChanged(available = false)
        assertEquals(UnifiedAgentEngine.LifecycleStage.NETWORK_INTERRUPTED, unified.stateFlow.value.stage)
        assertFalse(unified.stateFlow.value.networkAvailable)
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.CAMERA)
                is UnifiedAgentEngine.ActionGateDecision.Blocked
        )
        unified.onNetworkChanged(available = true)
        assertTrue(unified.stateFlow.value.networkAvailable)
        assertEquals(UnifiedAgentEngine.LifecycleStage.OBSERVE, unified.stateFlow.value.stage)
        assertTrue(unified.stateFlow.value.requiresContextRefresh)
    }
}
