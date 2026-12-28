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

    @Test
    fun redactsDigitsInVerificationCodeMessages() {
        assertEquals(
            "Your verification code is [code hidden]",
            ScreenTextSanitizer.label(
                isEditable = false,
                isPassword = false,
                text = "Your verification code is 482913",
                contentDescription = "",
                hint = ""
            )
        )
    }

    @Test
    fun redactsStandaloneNumericCodesFromSeparateTextNodes() {
        assertEquals(
            "[verification code hidden]",
            ScreenTextSanitizer.label(
                isEditable = false,
                isPassword = false,
                text = "482913",
                contentDescription = "",
                hint = ""
            )
        )
    }

    @Test
    fun redactsBanglaDigitsInStandaloneCodeNodes() {
        assertEquals(
            "[verification code hidden]",
            ScreenTextSanitizer.label(
                isEditable = false,
                isPassword = false,
                text = "৪৮২৯১৩",
                contentDescription = "",
                hint = ""
            )
        )
    }

    @Test
    fun redactsBanglaDigitsInBanglaVerificationMessages() {
        assertEquals(
            "আপনার যাচাইকরণ কোড [code hidden]",
            ScreenTextSanitizer.label(
                isEditable = false,
                isPassword = false,
                text = "আপনার যাচাইকরণ কোড ৪৮২৯১৩",
                contentDescription = "",
                hint = ""
            )
        )
    }
}
