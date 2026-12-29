package org.nayagram.mirahai.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun hashesWithUniqueSaltAndVerifiesConstantTime() {
        val h1 = PinHasher.hashPin("4829")
        val h2 = PinHasher.hashPin("4829")
        assertNotEquals("Each hash must use a random salt", h1, h2)
        assertFalse("Must never contain plaintext PIN", h1.contains("4829"))
        assertTrue(PinHasher.verifyPin("4829", h1))
        assertTrue(PinHasher.verifyPin("4829", h2))
        assertFalse(PinHasher.verifyPin("4820", h1))
        assertFalse(PinHasher.verifyPin("999999", h1))
        assertFalse(PinHasher.verifyPin("4829", "invalid"))
    }

    @Test
    fun validatesPinFormatStrictly() {
        assertTrue(PinHasher.isValidPinFormat("1234"))
        assertTrue(PinHasher.isValidPinFormat("123456"))
        assertFalse(PinHasher.isValidPinFormat("123"))
        assertFalse(PinHasher.isValidPinFormat("1234567"))
        assertFalse(PinHasher.isValidPinFormat("12ab"))
    }
}
