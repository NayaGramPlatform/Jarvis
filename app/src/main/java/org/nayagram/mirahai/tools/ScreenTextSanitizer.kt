package org.nayagram.mirahai.tools

/**
 * Produces safe labels for accessibility snapshots.
 *
 * Editable field values are private user input and must never be sent to the
 * model as screen text. Visible one-time verification codes are also sensitive,
 * including codes rendered as non-editable text in messaging applications.
 */
internal object ScreenTextSanitizer {

    private val VERIFICATION_CONTEXT = Regex(
        """(?i)\b(?:otp|one[- ]time(?:\s+(?:password|code))?|verification(?:\s+code)?|security\s+code|login\s+code|authentication\s+code|confirmation\s+code|(?:enter|use|your)\s+(?:the\s+)?(?:verification\s+)?code)\b"""
    )
    private val BANGLA_VERIFICATION_CONTEXT = Regex(
        """(?:ওটিপি|যাচাইকরণ\s*কোড|ভেরিফিকেশন\s*কোড|নিরাপত্তা\s*কোড|লগইন\s*কোড|একবার\s*ব্যবহারযোগ্য\s*কোড)"""
    )
    private val DIGIT_CODE = Regex("""(?<![\p{Nd}])[\p{Nd}]{4,8}(?![\p{Nd}])""")
    private val STANDALONE_NUMERIC_CODE = Regex("""^[\p{Nd}]{4,8}$""")

    fun label(
        isEditable: Boolean,
        isPassword: Boolean,
        text: String,
        contentDescription: String,
        hint: String
    ): String {
        val candidate = if (isEditable || isPassword) {
            if (isPassword) {
                hint.ifBlank { contentDescription }.ifBlank { "password field" }
            } else {
                hint.ifBlank { contentDescription }.ifBlank { "editable field" }
            }
        } else {
            text.ifBlank { contentDescription }.ifBlank { hint }
        }

        val normalized = candidate
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()

        val privacySafe = if (!isEditable && !isPassword) {
            when {
                STANDALONE_NUMERIC_CODE.matches(normalized) ->
                    "[verification code hidden]"
                VERIFICATION_CONTEXT.containsMatchIn(normalized) ||
                    BANGLA_VERIFICATION_CONTEXT.containsMatchIn(normalized) ->
                    DIGIT_CODE.replace(normalized, "[code hidden]")
                else -> normalized
            }
        } else {
            normalized
        }

        return privacySafe.take(60)
    }
}
