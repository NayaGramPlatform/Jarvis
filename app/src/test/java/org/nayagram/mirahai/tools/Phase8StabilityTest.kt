package org.nayagram.mirahai.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase8StabilityTest {

    @Test
    fun contactNamesWithDigitsStillRequireContactLookup() {
        assertFalse(DirectActionDeduplicator.isLikelyPhoneNumber("Rahim"))
        assertFalse(DirectActionDeduplicator.isLikelyPhoneNumber("Rahim 2"))
        assertFalse(DirectActionDeduplicator.isLikelyPhoneNumber("Office 1"))
        assertTrue(DirectActionDeduplicator.isLikelyPhoneNumber("01712345678"))
        assertTrue(DirectActionDeduplicator.isLikelyPhoneNumber("+8801712345678"))
        assertTrue(DirectActionDeduplicator.isLikelyPhoneNumber("12345"))
    }

    @Test
    fun whatsAppPhoneValidationRejectsEmptyOrShortDigits() {
        assertFalse(DirectActionDeduplicator.isValidWhatsAppPhone(""))
        assertFalse(DirectActionDeduplicator.isValidWhatsAppPhone("+"))
        assertFalse(DirectActionDeduplicator.isValidWhatsAppPhone("12345"))
        assertTrue(DirectActionDeduplicator.isValidWhatsAppPhone("+8801712345678"))
        assertTrue(DirectActionDeduplicator.isValidWhatsAppPhone("017123"))
    }

    @Test
    fun deduplicatorBlocksDuplicateCallsMessagesAndCommentsUntilReset() {
        val dedup = DirectActionDeduplicator()

        assertFalse(dedup.hasCalled("+8801712345678"))
        dedup.markCalled("+8801712345678")
        assertTrue(dedup.hasCalled("+880 1712-345678"))

        assertFalse(dedup.hasPreparedMessage("whatsapp", "+8801712345678", "Assalamu Alaikum"))
        dedup.markPreparedMessage("whatsapp", "+8801712345678", "Assalamu Alaikum")
        assertTrue(dedup.hasPreparedMessage("WHATSAPP", "+880 1712-345678", "Assalamu Alaikum"))
        assertFalse(dedup.hasPreparedMessage("sms", "+8801712345678", "Assalamu Alaikum"))
        assertFalse(dedup.hasPreparedMessage("whatsapp", "+8801712345678", "Different body"))

        assertFalse(dedup.hasPreparedComment("YouTube", "Great video!"))
        dedup.markPreparedComment("YouTube", "Great video!")
        assertTrue(dedup.hasPreparedComment("youtube", "Great video!"))
        assertFalse(dedup.hasPreparedComment("Facebook", "Great video!"))

        dedup.reset()
        assertFalse(dedup.hasCalled("+8801712345678"))
        assertFalse(dedup.hasPreparedMessage("whatsapp", "+8801712345678", "Assalamu Alaikum"))
        assertFalse(dedup.hasPreparedComment("YouTube", "Great video!"))
    }
}
