package org.nayagram.mirahai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardLayoutTest {

    @Test
    fun roundTripsCustomOrderVisibilityAndCompactState() {
        val base = DashboardLayoutSerializer.defaultLayout()
        val moved = DashboardLayoutSerializer.moveItem(base, 0, 2)
        val customized = moved.mapIndexed { idx, item ->
            if (idx == 0) item.copy(visible = false, compact = true) else item
        }
        val encoded = DashboardLayoutSerializer.encode(customized)
        val decoded = DashboardLayoutSerializer.decode(encoded)
        assertEquals(base.size, decoded.size)
        assertEquals(customized[0].id, decoded[0].id)
        assertFalse(decoded[0].visible)
        assertTrue(decoded[0].compact)
        assertEquals(base[0].id, decoded[2].id)
    }

    @Test
    fun decodeRecoversMissingModulesSafely() {
        val decoded = DashboardLayoutSerializer.decode("VOICE_ORBIT:1:1")
        assertEquals(DashboardModuleId.entries.size, decoded.size)
        assertEquals(DashboardModuleId.VOICE_ORBIT, decoded.first().id)
        assertTrue(decoded.first().compact)
    }
}
