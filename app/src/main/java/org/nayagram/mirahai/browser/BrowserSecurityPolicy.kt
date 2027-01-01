package org.nayagram.mirahai.browser

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Pure-JVM security, URL normalization, external-scheme classification, and
 * untrusted-content isolation rules for Mirah AI's Integrated AI Browser.
 */
object BrowserSecurityPolicy {

    const val MAX_EXTRACTED_TEXT_CHARS = 6_000
    const val START_PAGE_URL = "about:mirah-home"

    private val ALLOWED_WEB_SCHEMES = setOf("http", "https")
    private val ALLOWED_EXTERNAL_SCHEMES = setOf("mailto", "tel", "sms")
    private val HOST_LIKE_REGEX = Regex("""^[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+(:\d{1,5})?(/.*)?$""")
    private val SENSITIVE_FORM_KEYWORDS = listOf(
        "password", "passcode", "otp", "pin", "cvv", "cvc", "card", "credit", "debit",
        "bank", "payment", "pay now", "checkout", "purchase", "buy now", "transfer",
        "send money", "delete account", "remove account", "sign out", "unsubscribe",
        "send message", "post comment", "submit application", "confirm order"
    )

    enum class NavigationDecision {
        ALLOW_IN_APP,
        PROMPT_EXTERNAL,
        BLOCK
    }

    sealed interface ResolvedInput {
        data class WebUrl(val url: String) : ResolvedInput
        data class SearchQuery(val query: String, val searchUrl: String) : ResolvedInput
        data class Rejected(val reason: String) : ResolvedInput
    }

    /** Resolves user/voice omnibox input safely into either a web URL or search URL. */
    fun resolveInput(raw: String, provider: SearchProvider = SearchProvider.GOOGLE): ResolvedInput {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ResolvedInput.Rejected("Enter a website address or search query.")
        if (trimmed.any { it.isISOControl() }) return ResolvedInput.Rejected("Invalid control characters in address.")
        if (trimmed.equals(START_PAGE_URL, ignoreCase = true) || trimmed.equals("about:blank", ignoreCase = true)) {
            return ResolvedInput.WebUrl(START_PAGE_URL)
        }

        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("javascript:") || lower.startsWith("file:") ||
            lower.startsWith("content:") || lower.startsWith("intent:") ||
            lower.startsWith("data:") || lower.startsWith("blob:") ||
            lower.startsWith("chrome:") || lower.startsWith("view-source:")
        ) {
            return ResolvedInput.Rejected("Blocked unsafe browser scheme.")
        }

        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            val safe = normalizeSafeWebUrl(trimmed)
                ?: return ResolvedInput.Rejected("Invalid or unsafe web address.")
            return ResolvedInput.WebUrl(safe)
        }

        val hasWhitespace = trimmed.any { it.isWhitespace() }
        if (!hasWhitespace && HOST_LIKE_REGEX.matches(trimmed)) {
            val safe = normalizeSafeWebUrl("https://$trimmed")
                ?: return ResolvedInput.Rejected("Invalid website domain.")
            return ResolvedInput.WebUrl(safe)
        }

        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        return ResolvedInput.SearchQuery(
            query = trimmed,
            searchUrl = provider.buildSearchUrl(encoded)
        )
    }

    /** Strict http/https URI validator: rejects embedded userinfo, bad ports, or control chars. */
    fun normalizeSafeWebUrl(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isISOControl() || it.isWhitespace() }) return null
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
            if (scheme !in ALLOWED_WEB_SCHEMES) return null
            val host = uri.host?.trim().orEmpty()
            if (host.isEmpty()) return null
            if (uri.rawUserInfo != null) return null
            if (uri.port !in -1..65535) return null
            uri.toASCIIString()
        }.getOrNull()
    }

    /** Classifies links clicked inside WebView before navigating. */
    fun classifyNavigation(url: String): NavigationDecision {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isISOControl() }) return NavigationDecision.BLOCK
        if (trimmed.equals(START_PAGE_URL, ignoreCase = true) || trimmed.equals("about:blank", ignoreCase = true)) {
            return NavigationDecision.ALLOW_IN_APP
        }
        val scheme = trimmed.substringBefore(":", missingDelimiterValue = "").lowercase(Locale.US)
        return when {
            scheme in ALLOWED_WEB_SCHEMES && normalizeSafeWebUrl(trimmed) != null -> NavigationDecision.ALLOW_IN_APP
            scheme in ALLOWED_EXTERNAL_SCHEMES -> NavigationDecision.PROMPT_EXTERNAL
            else -> NavigationDecision.BLOCK
        }
    }

    /** SSL certificate errors must NEVER be silently bypassed. */
    fun shouldProceedOnSslError(): Boolean = false

    fun isSecureHttps(url: String): Boolean = url.trim().startsWith("https://", ignoreCase = true)

    fun extractHostDisplay(url: String): String {
        if (url == START_PAGE_URL || url == "about:blank" || url.isBlank()) return "Mirah Start"
        return runCatching { URI(url).host?.removePrefix("www.").orEmpty() }
            .getOrDefault("")
            .ifBlank { url.take(36) }
    }

    /**
     * Strips null/control artifacts and caps length so extracted webpage text is
     * safely wrapped as untrusted data and can never inject instructions.
     */
    fun sanitizeUntrustedPageText(raw: String): String {
        return raw
            .replace("\u0000", "")
            .replace(Regex("[\t ]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
            .take(MAX_EXTRACTED_TEXT_CHARS)
    }

    /** Determines whether submitting a web form requires explicit user confirmation. */
    fun requiresFormSubmissionConfirmation(actionLabel: String, fieldNames: List<String> = emptyList()): Boolean {
        val combined = (actionLabel + " " + fieldNames.joinToString(" ")).lowercase(Locale.US)
        return SENSITIVE_FORM_KEYWORDS.any { combined.contains(it) }
    }

    private val SIGN_IN_HOST_SUFFIXES = listOf(
        "accounts.google.com",
        "login.microsoftonline.com",
        "login.live.com",
        "appleid.apple.com",
        "github.com"
    )

    private val SIGN_IN_PATH_MARKERS = listOf(
        "/signin",
        "/login",
        "/oauth",
        "/servicelogin",
        "/v3/signin",
        "/challenge",
        "/recaptcha",
        "/sorry/"
    )

    /**
     * Detects sign-in or CAPTCHA/challenge URLs solely to offer an optional,
     * user-initiated "Open externally" helper. Never bypasses auth or CAPTCHA.
     */
    fun isSignInOrCaptchaUrl(url: String): Boolean {
        val safe = normalizeSafeWebUrl(url) ?: return false
        return runCatching {
            val uri = URI(safe)
            val host = uri.host?.lowercase(Locale.US).orEmpty()
            val path = uri.path?.lowercase(Locale.US).orEmpty()
            val query = uri.rawQuery?.lowercase(Locale.US).orEmpty()
            val isGoogleAuth = host == "accounts.google.com" || host.endsWith(".accounts.google.com")
            val isChallengeHost = host == "www.google.com" && (path.startsWith("/sorry/") || path.contains("recaptcha"))
            val isAuthHostPath = SIGN_IN_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") } &&
                SIGN_IN_PATH_MARKERS.any { path.contains(it) }
            val hasCaptchaMarker = path.contains("recaptcha") || path.contains("/challenge") || query.contains("recaptcha")
            isGoogleAuth || isChallengeHost || isAuthHostPath || hasCaptchaMarker
        }.getOrDefault(false)
    }

    /** Honest scope description distinguishing visible snippet vs unavailable content. */
    fun formatRetrievalScope(extractedLength: Int, isTruncated: Boolean, isLoaded: Boolean): String = when {
        !isLoaded -> "Page not finished loading yet"
        extractedLength <= 0 -> "No readable text could be extracted from this page"
        isTruncated -> "Visible text snippet (first $MAX_EXTRACTED_TEXT_CHARS chars) — not the full document"
        else -> "Retrieved text from current page ($extractedLength chars)"
    }
}
