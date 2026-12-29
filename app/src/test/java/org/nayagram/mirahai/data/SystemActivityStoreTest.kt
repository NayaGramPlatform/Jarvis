package org.nayagram.mirahai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemActivityStoreTest {

    @Test
    fun recordsNewestFirstRespectsBoundAndClears() {
        val store = SystemActivityStore(maxEvents = 3)
        store.record(ActivityCategory.VOICE, ActivityStatus.STARTED, "First", timestampMs = 1L)
        store.record(ActivityCategory.ACTION, ActivityStatus.COMPLETED, "Second", timestampMs = 2L)
        store.record(ActivityCategory.RECOVERY, ActivityStatus.RECOVERING, "Third", timestampMs = 3L)
        store.record(ActivityCategory.PROFILE, ActivityStatus.INFO, "Fourth", timestampMs = 4L)

        val snap = store.snapshot()
        assertEquals(3, snap.size)
        assertEquals("Fourth", snap[0].title)
        assertEquals("Third", snap[1].title)
        assertEquals("Second", snap[2].title)

        store.clear()
        assertTrue(store.snapshot().isEmpty())
    }

    @Test
    fun sanitizerRedactsKeysSecretsAndCardNumbers() {
        val raw = "key=AIzaSyTestFakeKey1234567890 password=mysecret otp=482910 card 4111 1111 1111 1111"
        val cleaned = ActivityEventSanitizer.sanitize(raw, maxChars = 140)
        assertFalse(cleaned.contains("AIzaSyTestFakeKey"))
        assertFalse(cleaned.contains("mysecret"))
        assertFalse(cleaned.contains("482910"))
        assertFalse(cleaned.contains("4111 1111"))
        assertTrue(cleaned.contains("[redacted]"))
    }
}
