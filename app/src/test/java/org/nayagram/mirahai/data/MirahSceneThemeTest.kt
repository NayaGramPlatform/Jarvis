package org.nayagram.mirahai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.live.LiveVoiceState

class MirahSceneThemeTest {

    @Test
    fun fourPortraitThemesHaveUniqueIds() {
        val portraits = MirahSceneTheme.PORTRAIT_THEMES
        assertEquals(4, portraits.size)
        assertEquals(4, portraits.map { it.id }.toSet().size)
        assertTrue(portraits.all { it.isPortraitScene })
        assertFalse(MirahSceneTheme.MINIMAL_HUD.isPortraitScene)
    }

    @Test
    fun fromIdFallsBackToDefaultOnUnknownOrBlank() {
        assertEquals(MirahSceneTheme.DEFAULT, MirahSceneTheme.fromId(null))
        assertEquals(MirahSceneTheme.DEFAULT, MirahSceneTheme.fromId(""))
        assertEquals(MirahSceneTheme.DEFAULT, MirahSceneTheme.fromId("unknown_theme"))
        assertEquals(MirahSceneTheme.CITY_NIGHT, MirahSceneTheme.fromId("CITY_NIGHT"))
        assertEquals(MirahSceneTheme.CRESCENT_STUDIO, MirahSceneTheme.fromId("crescent_studio"))
        assertEquals(MirahSceneTheme.SCHOLAR_DESK, MirahSceneTheme.fromId("scholar_desk"))
        assertEquals(MirahSceneTheme.NEON_RING, MirahSceneTheme.fromId("neon_ring"))
        assertEquals(MirahSceneTheme.MINIMAL_HUD, MirahSceneTheme.fromId("minimal_hud"))
    }

    @Test
    fun moodPolicyReflectsVoiceStateAndEmotionCues() {
        assertEquals(MirahMood.CALM, MirahMoodPolicy.resolve(LiveVoiceState.DISCONNECTED, false, 0f))
        assertEquals(MirahMood.LISTENING, MirahMoodPolicy.resolve(LiveVoiceState.LISTENING, false, 0.2f))
        assertEquals(MirahMood.THINKING, MirahMoodPolicy.resolve(LiveVoiceState.THINKING, false, 0.1f))
        assertEquals(MirahMood.SPEAKING, MirahMoodPolicy.resolve(LiveVoiceState.SPEAKING, false, 0.4f))
        assertEquals(MirahMood.HAPPY, MirahMoodPolicy.resolve(LiveVoiceState.SPEAKING, false, 0.85f))
        assertEquals(MirahMood.ALERT, MirahMoodPolicy.resolve(LiveVoiceState.LISTENING, true, 0.2f))
        assertEquals(MirahMood.HAPPY, MirahMoodPolicy.resolve(LiveVoiceState.SPEAKING, false, 0.3f, "Alhamdulillah!"))
        assertEquals(MirahMood.EMPATHY, MirahMoodPolicy.resolve(LiveVoiceState.SPEAKING, false, 0.3f, "I am sorry you feel sad"))
    }
}
