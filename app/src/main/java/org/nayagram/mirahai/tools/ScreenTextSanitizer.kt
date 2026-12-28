package org.nayagram.mirahai.tools

/**
 * Produces safe labels for accessibility snapshots.
 *
 * Editable field values are private user input and must never be sent to the
 * model as screen text. Hints/descriptions may be used only as field labels.
 */
internal object ScreenTextSanitizer {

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

        return candidate
            .replace('\\n', ' ')
            .replace('\\r', ' ')
            .replace(Regex("""\\s+"""), " ")
            .trim()
            .take(60)
    }
}
