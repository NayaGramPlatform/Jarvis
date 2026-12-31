package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.agent.UnifiedAgentEngine
import org.nayagram.mirahai.browser.AiBrowserEngine
import org.nayagram.mirahai.browser.BrowserSecurityPolicy
import org.nayagram.mirahai.browser.PendingFormConfirmation
import org.nayagram.mirahai.data.AssistantPersona

/**
 * Deterministic JVM unit tests for every reliability defect confirmed during
 * the Phase 18 post-Phase-17 audit.
 *
 * Automated JVM tests ONLY — physical-device checks (real rotation, Wi-Fi/cellular
 * handoff, WebView rendering, CameraX, Accessibility overlay, biometrics) remain
 * DEVICE TEST REQUIRED until executed on authorized Android hardware.
 */
class Phase18ReliabilityTest {

    @Test
    fun networkLossAndRecovery_neverOverridesManualPauseOrCancel() {
        val unified = UnifiedAgentEngine()
        unified.beginTask("Click button", UnifiedAgentEngine.Modality.SCREEN, AssistantPersona.MIRAH)
        unified.recordScreenObservation("YouTube", "sig1", "VIDEO_PLAYER")
        unified.onUserTakeover("User grabbed cursor")
        assertEquals(UnifiedAgentEngine.LifecycleStage.PAUSED_USER_CONTROL, unified.stateFlow.value.stage)

        // Wi-Fi drops and reconnects while paused: must remain PAUSED_USER_CONTROL with stale screen cleared.
        unified.onNetworkChanged(available = false)
        assertEquals(UnifiedAgentEngine.LifecycleStage.PAUSED_USER_CONTROL, unified.stateFlow.value.stage)
        assertFalse(unified.hasFreshScreen())
        assertTrue(unified.stateFlow.value.requiresContextRefresh)

        unified.onNetworkChanged(available = true)
        assertEquals(UnifiedAgentEngine.LifecycleStage.PAUSED_USER_CONTROL, unified.stateFlow.value.stage)
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.SCREEN)
                is UnifiedAgentEngine.ActionGateDecision.Blocked
        )

        // Same invariant holds for CANCELLED tasks.
        unified.beginTask("Open browser", UnifiedAgentEngine.Modality.BROWSER, AssistantPersona.AZIR, allowDuplicate = true)
        unified.cancelActiveTask("User cancelled")
        unified.onNetworkChanged(available = false)
        assertEquals(UnifiedAgentEngine.LifecycleStage.CANCELLED, unified.stateFlow.value.stage)
        unified.onNetworkChanged(available = true)
        assertEquals(UnifiedAgentEngine.LifecycleStage.CANCELLED, unified.stateFlow.value.stage)
    }

    @Test
    fun networkRecovery_clearsStaleScreenAndCameraObservationsAndBlocksBrowserOffline() {
        val unified = UnifiedAgentEngine()
        unified.beginTask("Summarize page", UnifiedAgentEngine.Modality.BROWSER, AssistantPersona.JARIF)
        unified.recordScreenObservation("Browser", "sig2", "PAGE")
        unified.recordCameraObservation("What is this?", "Receipt", "Rear")
        assertTrue(unified.hasFreshScreen())
        assertTrue(unified.hasFreshCamera())

        unified.onNetworkChanged(available = false)
        assertEquals(UnifiedAgentEngine.LifecycleStage.NETWORK_INTERRUPTED, unified.stateFlow.value.stage)
        assertFalse(unified.hasFreshScreen())
        assertFalse(unified.hasFreshCamera())
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.BROWSER)
                is UnifiedAgentEngine.ActionGateDecision.Blocked
        )
        assertTrue(
            unified.validateExecution(UnifiedAgentEngine.Modality.VOICE)
                is UnifiedAgentEngine.ActionGateDecision.Blocked
        )

        unified.onNetworkChanged(available = true)
        assertEquals(UnifiedAgentEngine.LifecycleStage.OBSERVE, unified.stateFlow.value.stage)
        assertTrue(unified.stateFlow.value.requiresContextRefresh)
        assertFalse(unified.hasFreshScreen())
        assertFalse(unified.hasFreshCamera())
    }

    @Test
    fun transitionStageAndRetry_cannotOverwriteLockedStates() {
        val unified = UnifiedAgentEngine()
        unified.beginTask("Edit draft", UnifiedAgentEngine.Modality.BROWSER, AssistantPersona.MIRAH)
        unified.onUserTakeover("Manual control")

        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.EXECUTE, "Stale callback")
        assertEquals(UnifiedAgentEngine.LifecycleStage.PAUSED_USER_CONTROL, unified.stateFlow.value.stage)
        assertFalse(unified.tryConsumeRetry("Auto retry"))
        assertEquals(UnifiedAgentEngine.LifecycleStage.PAUSED_USER_CONTROL, unified.stateFlow.value.stage)

        // Waiting confirmation is preserved on network drop too.
        unified.beginTask("Confirm form", UnifiedAgentEngine.Modality.BROWSER, AssistantPersona.MIRAH, allowDuplicate = true)
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.WAITING_CONFIRMATION, "Waiting")
        unified.onNetworkChanged(available = false)
        assertEquals(UnifiedAgentEngine.LifecycleStage.WAITING_CONFIRMATION, unified.stateFlow.value.stage)

        // Cancelled task ignores late transitionStage attempts.
        unified.cancelActiveTask("Stopped")
        unified.transitionStage(UnifiedAgentEngine.LifecycleStage.COMPLETED, "Late done")
        assertEquals(UnifiedAgentEngine.LifecycleStage.CANCELLED, unified.stateFlow.value.stage)
    }

    @Test
    fun browserFormConfirmation_isAtomicAndClearedOnTabSwitchOrClearData() {
        val events = mutableListOf<String>()
        val engine = AiBrowserEngine(
            onStateObserver = { ev, _, _ -> events.add(ev) }
        )
        val tab1 = engine.stateFlow.value.activeTabId
        val req = PendingFormConfirmation(
            actionLabel = "Submit form?",
            summary = "Send message",
            targetUrl = "https://example.com/ok"
        )
        engine.setPendingFormConfirmation(req)
        assertNotNull(engine.stateFlow.value.pendingFormConfirmation)

        // Double tap simulation: only first consume succeeds.
        val first = engine.consumePendingFormConfirmation()
        val second = engine.consumePendingFormConfirmation()
        assertNotNull(first)
        assertNull(second)
        assertEquals(1, events.count { it == "form_cleared" })

        // Tab switch clears stale confirmation.
        engine.setPendingFormConfirmation(req)
        val tab2 = engine.newTab("https://example.org", fromAi = false)
        assertNull(engine.stateFlow.value.pendingFormConfirmation)
        engine.setPendingFormConfirmation(req)
        engine.switchTab(tab1)
        assertNull(engine.stateFlow.value.pendingFormConfirmation)

        // clearHistoryAndData clears stale confirmation and emits no duplicate form_cleared when already null.
        val clearedCountBefore = events.count { it == "form_cleared" }
        engine.setPendingFormConfirmation(null)
        assertEquals(clearedCountBefore, events.count { it == "form_cleared" })
        engine.setPendingFormConfirmation(req)
        engine.clearHistoryAndData()
        assertNull(engine.stateFlow.value.pendingFormConfirmation)

        // Scheme safety check stays enforced.
        assertEquals(
            BrowserSecurityPolicy.NavigationDecision.BLOCK,
            BrowserSecurityPolicy.classifyNavigation("content://com.example/secret")
        )
        assertEquals(
            BrowserSecurityPolicy.NavigationDecision.BLOCK,
            BrowserSecurityPolicy.classifyNavigation("javascript:void(0)")
        )
        assertNotNull(tab2.id)
    }
}
