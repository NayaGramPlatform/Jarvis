package org.nayagram.mirahai.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebUrlValidatorTest {

    @Test
    fun addsHttpsToPlainWebAddress() {
        assertEquals("https://example.com/path", WebUrlValidator.normalize("example.com/path"))
    }

    @Test
    fun preservesHttpAndHttpsAddresses() {
        assertEquals("http://example.com", WebUrlValidator.normalize("http://example.com"))
        assertEquals("https://example.com", WebUrlValidator.normalize("https://example.com"))
    }

    @Test
    fun rejectsNonWebSchemes() {
        assertNull(WebUrlValidator.normalize("javascript:alert(1)"))
        assertNull(WebUrlValidator.normalize("intent://example.com"))
        assertNull(WebUrlValidator.normalize("file:///tmp/example"))
        assertNull(WebUrlValidator.normalize("tel:+123456789"))
    }

    @Test
    fun rejectsMalformedOrCredentialBearingAddresses() {
        assertNull(WebUrlValidator.normalize(""))
        assertNull(WebUrlValidator.normalize("https://"))
        assertNull(WebUrlValidator.normalize("https://user:pass@example.com"))
        assertNull(WebUrlValidator.normalize("https://example.com bad"))
    }

    @Test
    fun trimsOuterWhitespace() {
        assertEquals("https://example.com", WebUrlValidator.normalize("  example.com  "))
    }
}
