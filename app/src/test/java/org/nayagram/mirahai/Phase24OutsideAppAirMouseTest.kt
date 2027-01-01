package org.nayagram.mirahai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.cursor.AirMousePolicy

class Phase24OutsideAppAirMouseTest {

    @Test
    fun gestureTimingAndWatchdogConstantsAreReliableFor60HzDevices() {
        assertTrue(AirMousePolicy.TAP_DURATION_MS >= 60L)
        assertTrue(AirMousePolicy.PANEL_CLEAR_DELAY_MS >= 60L)
        assertTrue(AirMousePolicy.PANEL_RESTORE_DELAY_MS > AirMousePolicy.PANEL_CLEAR_DELAY_MS)
        assertTrue(AirMousePolicy.GESTURE_WATCHDOG_TIMEOUT_MS >= 2000L)
    }

    @Test
    fun overlayRectHitTestRespectsDodgePadding() {
        assertTrue(
            AirMousePolicy.isPointInsideRect(
                px = 390f, py = 500f,
                left = 400, top = 400, right = 600, bottom = 700,
                paddingPx = AirMousePolicy.OVERLAY_HIT_PADDING_PX
            )
        )
        assertFalse(
            AirMousePolicy.isPointInsideRect(
                px = 390f, py = 500f,
                left = 400, top = 400, right = 600, bottom = 700,
                paddingPx = 0
            )
        )
    }

    @Test
    fun autoRestoreOverlayRunsOnlyWhenAllConditionsHold() {
        assertTrue(
            AirMousePolicy.shouldAutoRestoreOverlay(
                floatingCursorEnabled = true,
                airMouseRequested = true,
                serviceConnected = true
            )
        )
        assertFalse(
            AirMousePolicy.shouldAutoRestoreOverlay(
                floatingCursorEnabled = false,
                airMouseRequested = true,
                serviceConnected = true
            )
        )
        assertFalse(
            AirMousePolicy.shouldAutoRestoreOverlay(
                floatingCursorEnabled = true,
                airMouseRequested = false,
                serviceConnected = true
            )
        )
        assertFalse(
            AirMousePolicy.shouldAutoRestoreOverlay(
                floatingCursorEnabled = true,
                airMouseRequested = true,
                serviceConnected = false
            )
        )
    }

    @Test
    fun clickPixelsStayStrictlyInsideScreenBoundsAcrossResolutions() {
        val (x1, y1) = AirMousePolicy.resolveClickPixels(0f, 0f, 1080f, 2400f)
        assertTrue(x1 >= 1f && y1 >= 1f)
        assertEquals(0.02f * 1080f, x1, 0.5f)
        assertEquals(0.02f * 2400f, y1, 0.5f)

        val (x2, y2) = AirMousePolicy.resolveClickPixels(1f, 1f, 1080f, 2400f)
        assertTrue(x2 <= 1079f && y2 <= 2399f)
    }
}
