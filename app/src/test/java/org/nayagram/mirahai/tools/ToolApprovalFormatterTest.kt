package org.nayagram.mirahai.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolApprovalFormatterTest {
    @Test
    fun formatsConsequentialToolsClearlyWithoutLeakingTypedText() {
        val typed = ToolApprovalFormatter.describe(
            "type_text",
            mapOf("label" to "Message", "text" to "super-secret-otp-9988")
        )
        assertFalse("Must never show raw typed text in approval dialog", typed.contains("super-secret-otp-9988"))
        assertTrue(typed.contains("21 characters"))
        assertTrue(typed.contains("Message"))

        assertEquals(
            "Place phone call to: Mom",
            ToolApprovalFormatter.describe("call_contact", mapOf("name" to "  Mom\n"))
        )
        assertEquals(
            "Open link: https://example.com",
            ToolApprovalFormatter.describe("open_url", mapOf("url" to "https://example.com"))
        )
        assertEquals(
            "Turn flashlight on",
            ToolApprovalFormatter.describe("set_flashlight", mapOf("on" to "true"))
        )
        assertEquals(
            "Set alarm for 7:05",
            ToolApprovalFormatter.describe("set_alarm", mapOf("hour" to "7", "minute" to "5"))
        )
        val draftDesc = ToolApprovalFormatter.describe(
            "prepare_message",
            mapOf("recipient" to "Karim", "body" to "private-draft-text", "channel" to "whatsapp")
        )
        assertFalse(draftDesc.contains("private-draft-text"))
        assertTrue(draftDesc.contains("WHATSAPP"))
        assertTrue(draftDesc.contains("Karim"))
        assertTrue(draftDesc.contains("18 characters"))
    }

    @Test
    fun stripsControlCharactersFromToolArguments() {
        val desc = ToolApprovalFormatter.describe("open_app", mapOf("app_name" to "Maps\u0000\nNow"))
        assertFalse(desc.any { it.isISOControl() })
        assertEquals("Open app: Maps Now", desc)
    }
}
