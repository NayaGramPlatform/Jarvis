package org.nayagram.mirahai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {
    @Test
    fun defaultFromInvalidOrNullIsLight() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromId(null))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromId(""))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromId("unknown"))
    }

    @Test
    fun parsesKnownIdsCaseInsensitively() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromId("LIGHT"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromId(" dark "))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromId("System"))
    }

    @Test
    fun resolvesEffectiveDarkPolarity() {
        assertFalse(ThemeMode.LIGHT.resolveIsDark(systemIsDark = true))
        assertFalse(ThemeMode.LIGHT.resolveIsDark(systemIsDark = false))
        assertTrue(ThemeMode.DARK.resolveIsDark(systemIsDark = false))
        assertTrue(ThemeMode.DARK.resolveIsDark(systemIsDark = true))
        assertTrue(ThemeMode.SYSTEM.resolveIsDark(systemIsDark = true))
        assertFalse(ThemeMode.SYSTEM.resolveIsDark(systemIsDark = false))
    }
}
