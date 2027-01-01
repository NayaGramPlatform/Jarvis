package org.nayagram.mirahai.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoboticSoundSynthesizerTest {

    @Test
    fun synthesizesAllEighteenCuesAsValidPcm16() {
        assertEquals(20, RoboticSoundCue.entries.size)
        assertTrue(RoboticSoundCue.entries.contains(RoboticSoundCue.RECOVERY_DONE))
        assertTrue(RoboticSoundCue.entries.contains(RoboticSoundCue.ACTION_EXECUTE))
        assertTrue(RoboticSoundCue.entries.contains(RoboticSoundCue.AIR_MOUSE_CLICK))
        for (cue in RoboticSoundCue.entries) {
            val pcm = RoboticSoundSynthesizer.synthesize(cue, volume = 0.5f)
            assertTrue("Expected non-empty PCM for $cue", pcm.size > 1000)
            assertEquals("Expected 16-bit even byte length for $cue", 0, pcm.size % 2)
        }
    }

    @Test
    fun everySoundCategoryHasAtLeastOneCue() {
        for (category in SoundCategory.entries) {
            assertTrue(
                "Expected at least one cue in category $category",
                RoboticSoundCue.entries.any { it.category == category }
            )
        }
    }

    @Test
    fun zeroVolumeProducesSilenceAndNeverOverflows() {
        assertEquals(0, RoboticSoundSynthesizer.synthesize(RoboticSoundCue.POWER_ON, 0f).size)
        val loud = RoboticSoundSynthesizer.synthesize(RoboticSoundCue.AI_CORE_ACTIVATION, 1f)
        var maxSample = 0
        for (i in 0 until loud.size step 2) {
            val lo = loud[i].toInt() and 0xFF
            val hi = loud[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val abs = if (sample < 0) -sample else sample
            if (abs > maxSample) maxSample = abs
        }
        assertTrue("Expected subtle non-clipping peak, got $maxSample", maxSample in 1000..16000)
    }
}
