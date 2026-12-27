package org.nayagram.mirahai.data

/**
 * Pure policy layer protecting user memory and preferences.
 * Never persists sensitive credentials or secrets without explicit consent.
 */
object MemoryPolicy {
    const val MAX_MEMORY_NOTES = 25
    const val MAX_NOTE_CHARS = 240
    const val MAX_USER_NAME_CHARS = 48

    val SUPPORTED_LANGUAGES = listOf("auto", "bn", "en")

    private val SENSITIVE_PATTERNS = listOf(
        Regex("""AIza[0-9A-Za-z_\-]{20,}"""),
        Regex("""ghp_[0-9A-Za-z]{20,}"""),
        Regex("""sk-[0-9A-Za-z_\-]{20,}"""),
        Regex("""(?i)\b(password|passwd|passcode|pin|otp|cvv|cvc|secret\s*key|api\s*key|private\s*key)\b\s*[:=]?\s*\S*"""),
        Regex("""(পাসওয়ার্ড|পাসওয়ার্ড|ওটিপি|পিন)"""),
        Regex("""\b(?:\d[ -]*?){13,19}\b""") // Likely payment card number
    )

    sealed interface SaveResult {
        data class Allowed(val normalizedText: String) : SaveResult
        data object MemoryDisabled : SaveResult
        data object Blank : SaveResult
        data object SensitiveBlocked : SaveResult
        data object LimitReached : SaveResult
    }

    fun normalizeLanguage(raw: String?): String {
        val cleaned = raw?.trim()?.lowercase().orEmpty()
        return if (cleaned in SUPPORTED_LANGUAGES) cleaned else "auto"
    }

    fun languageDisplayLabel(code: String): String = when (normalizeLanguage(code)) {
        "bn" -> "বাংলা"
        "en" -> "english"
        else -> "auto"
    }

    fun sanitizeUserName(raw: String?): String =
        raw.orEmpty()
            .replace(Regex("""\s+"""), " ")
            .filterNot { it.isISOControl() }
            .trim()
            .take(MAX_USER_NAME_CHARS)

    fun containsLikelySensitiveData(text: String): Boolean =
        SENSITIVE_PATTERNS.any { it.containsMatchIn(text) }

    fun validateMemoryNote(
        memoryEnabled: Boolean,
        existingCount: Int,
        rawText: String,
        explicitSensitiveConsent: Boolean = false
    ): SaveResult {
        if (!memoryEnabled) return SaveResult.MemoryDisabled
        val normalized = rawText
            .replace(Regex("""\s+"""), " ")
            .filterNot { it.isISOControl() }
            .trim()
            .take(MAX_NOTE_CHARS)
        if (normalized.isEmpty()) return SaveResult.Blank
        if (existingCount >= MAX_MEMORY_NOTES) return SaveResult.LimitReached
        if (!explicitSensitiveConsent && containsLikelySensitiveData(normalized)) {
            return SaveResult.SensitiveBlocked
        }
        return SaveResult.Allowed(normalized)
    }
}
