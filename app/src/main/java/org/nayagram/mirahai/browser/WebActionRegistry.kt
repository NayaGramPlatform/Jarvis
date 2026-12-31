package org.nayagram.mirahai.browser

import java.util.Locale

/**
 * Structured registry of safe in-app browser actions plus forbidden-request
 * blocking (no CAPTCHA/paywall bypass, cookie/token theft, auth evasion).
 */
object WebActionRegistry {

    enum class WebActionType(val wireName: String, val isLowRisk: Boolean) {
        NAVIGATE("navigate", true),
        SEARCH("search", true),
        SCROLL_DOWN("scroll_down", true),
        SCROLL_UP("scroll_up", true),
        GO_BACK("go_back", true),
        GO_FORWARD("go_forward", true),
        RELOAD("reload", true),
        STOP("stop", true),
        NEW_TAB("new_tab", true),
        CLOSE_TAB("close_tab", true),
        SWITCH_TAB("switch_tab", true),
        FIND_TEXT("find_text", true),
        READ_SUMMARIZE("read_summarize", true),
        OPEN_HOME("open_home", true),
        TOGGLE_DESKTOP("toggle_desktop", true);

        companion object {
            fun fromWireName(name: String): WebActionType? {
                val clean = name.trim().lowercase(Locale.US)
                return entries.firstOrNull { it.wireName == clean }
            }
        }
    }

    data class ActionDescriptor(
        val type: WebActionType,
        val description: String,
        val requiresTargetArg: Boolean = false
    )

    private val FORBIDDEN_PATTERNS = listOf(
        "bypass captcha", "solve captcha", "captcha bypass", "ক্যাপচা বাইপাস",
        "bypass paywall", "paywall bypass", "পেওয়াল",
        "steal cookie", "session cookie", "steal token", "steal password",
        "evade login", "bypass auth", "bypass security", "hack"
    )

    val ALL_ACTIONS: List<ActionDescriptor> = listOf(
        ActionDescriptor(WebActionType.NAVIGATE, "Open a safe http/https URL in the in-app browser", true),
        ActionDescriptor(WebActionType.SEARCH, "Search the web using the configured search provider", true),
        ActionDescriptor(WebActionType.SCROLL_DOWN, "Scroll down the current webpage"),
        ActionDescriptor(WebActionType.SCROLL_UP, "Scroll up the current webpage"),
        ActionDescriptor(WebActionType.GO_BACK, "Navigate back in the active tab"),
        ActionDescriptor(WebActionType.GO_FORWARD, "Navigate forward in the active tab"),
        ActionDescriptor(WebActionType.RELOAD, "Reload the active webpage"),
        ActionDescriptor(WebActionType.STOP, "Stop loading the active webpage"),
        ActionDescriptor(WebActionType.NEW_TAB, "Open a new browser tab"),
        ActionDescriptor(WebActionType.CLOSE_TAB, "Close the active or specified tab"),
        ActionDescriptor(WebActionType.SWITCH_TAB, "Switch to another open tab", true),
        ActionDescriptor(WebActionType.FIND_TEXT, "Find text on the current webpage", true),
        ActionDescriptor(WebActionType.READ_SUMMARIZE, "Read and explain or summarize visible page content"),
        ActionDescriptor(WebActionType.OPEN_HOME, "Return to the Mirah AI browser start page"),
        ActionDescriptor(WebActionType.TOGGLE_DESKTOP, "Toggle desktop/mobile site view")
    )

    /** Returns an honest refusal message if the request asks for forbidden automation. */
    fun checkForbiddenRequest(text: String): String? {
        val lower = text.trim().lowercase(Locale.US)
        if (FORBIDDEN_PATTERNS.any { lower.contains(it) }) {
            return "I cannot bypass CAPTCHAs, paywalls, authentication, or access protected cookies/credentials. I paused automation so you can handle that directly in the browser."
        }
        return null
    }

    /** Lightweight Bengali + English voice intent helper for instant local routing. */
    fun parseDirectCommand(raw: String): Pair<WebActionType, String>? {
        val clean = raw.trim()
        val lower = clean.lowercase(Locale.US)
        if (clean.isEmpty()) return null
        return when {
            "new tab" in lower || "নতুন ট্যাব" in clean -> WebActionType.NEW_TAB to ""
            "close tab" in lower || "ট্যাব বন্ধ" in clean -> WebActionType.CLOSE_TAB to ""
            "go back" in lower || "আগের পেজ" in clean || "পিছনে যাও" in clean -> WebActionType.GO_BACK to ""
            "go forward" in lower || "পরের পেজ" in clean || "সামনে যাও" in clean -> WebActionType.GO_FORWARD to ""
            "scroll down" in lower || "নিচে যাও" in clean || "নিচে স্ক্রল" in clean -> WebActionType.SCROLL_DOWN to ""
            "scroll up" in lower || "উপরে যাও" in clean || "উপরে স্ক্রল" in clean -> WebActionType.SCROLL_UP to ""
            "reload" in lower || "refresh" in lower || "রিলোড" in clean -> WebActionType.RELOAD to ""
            "desktop mode" in lower || "ডেস্কটপ মোড" in clean -> WebActionType.TOGGLE_DESKTOP to ""
            "summarize" in lower || "explain this page" in lower || "explain this webpage" in lower ||
                "সারাংশ" in clean || "বাংলায় ব্যাখ্যা" in clean || "ব্যাখ্যা করো" in clean ->
                WebActionType.READ_SUMMARIZE to clean
            lower.startsWith("search for ") ->
                WebActionType.SEARCH to clean.substringAfter(" ").substringAfter(" ").trim()
            lower.startsWith("open google") || "গুগল খোলো" in clean ->
                WebActionType.NAVIGATE to "https://www.google.com/"
            else -> null
        }
    }
}
