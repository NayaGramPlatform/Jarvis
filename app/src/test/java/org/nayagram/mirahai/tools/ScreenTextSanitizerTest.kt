package org.nayagram.mirahai.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenTextSanitizerTest {

    @Test
    fun hidesExistingTextInEditableFields() {
        assertEquals(
            "Message",
            ScreenTextSanitizer.label(
                isEditable = true,
                isPassword = false,
                text = "private draft content",
                contentDescription = "",
                hint = "Message"
            )
        )
    }

    @Test
    fun usesGenericLabelWhenEditableFieldHasNoHintOrDescription() {
        assertEquals(
            "editable field",
            ScreenTextSanitizer.label(
                isEditable = true,
                isPassword = false,
                text = "private content",
                contentDescription = "",
                hint = ""
            )
        )
    }

    @Test
    fun neverExposesPasswordFieldValue() {
        assertEquals(
            "Password",
            ScreenTextSanitizer.label(
                isEditable = true,
                isPassword = true,
                text = "secret-value",
                contentDescription = "",
                hint = "Password"
            )
        )
    }

    @Test
    fun keepsOrdinaryNonEditableLabels() {
        assertEquals(
            "Send message",
            ScreenTextSanitizer.label(
                isEditable = false,
                isPassword = false,
                text = "Send message",
                contentDescription = "",
                hint = ""
            )
        )
    }
}
