package org.nayagram.mirahai.data

import java.util.Locale

/**
 * Pure display-casing helper so product and persona titles render with refined
 * title casing ("Mirah AI", "Chat with Mirah") without renaming internal IDs,
 * enums, or saved preference keys.
 */
object BrandTypography {
    const val APP_DISPLAY_NAME: String = "Mirah AI"

    fun formatDisplayName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return APP_DISPLAY_NAME
        return trimmed.split(Regex("\\s+")).joinToString(" ") { word ->
            when {
                word.equals("AI", ignoreCase = true) -> "AI"
                word.equals("API", ignoreCase = true) -> "API"
                word.equals("MIRAH", ignoreCase = true) -> "Mirah"
                word.equals("AZIR", ignoreCase = true) -> "Azir"
                word.equals("MAYA", ignoreCase = true) -> "Maya"
                word.all { it.isUpperCase() || !it.isLetter() } && word.length > 2 ->
                    word.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
                else -> word
            }
        }
    }

    fun shortFirstName(raw: String): String {
        val formatted = formatDisplayName(raw)
        return formatted.substringBefore(' ').ifBlank { "Mirah" }
    }

    /**
     * Splits a brand title like "Mirah AI" into (primaryWord, accentSuffix)
     * so UI headers can apply balanced Royal Blue + Cyan/Emerald styling.
     */
    fun splitBrandParts(raw: String): Pair<String, String> {
        val formatted = formatDisplayName(raw)
        val spaceIdx = formatted.indexOf(' ')
        return if (spaceIdx > 0) {
            formatted.substring(0, spaceIdx) to formatted.substring(spaceIdx + 1)
        } else {
            formatted to ""
        }
    }
}
