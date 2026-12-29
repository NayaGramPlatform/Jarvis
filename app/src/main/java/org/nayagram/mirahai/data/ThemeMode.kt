package org.nayagram.mirahai.data

/**
 * User-selectable appearance mode.
 * Default for new installs is LIGHT to deliver Mirah AI's bright luxury glass identity.
 */
enum class ThemeMode(val id: String, val label: String) {
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    SYSTEM("system", "System");

    fun resolveIsDark(systemIsDark: Boolean): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        SYSTEM -> systemIsDark
    }

    companion object {
        fun fromId(raw: String?): ThemeMode =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: LIGHT
    }
}
