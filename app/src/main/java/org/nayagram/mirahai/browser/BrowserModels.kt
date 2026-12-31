package org.nayagram.mirahai.browser

/**
 * Shared immutable models for Mirah AI's Integrated AI Browser.
 */
enum class BrowserControlStatus(val displayLabel: String) {
    USER_CONTROLLED("User controlled"),
    AI_PREPARING("AI preparing"),
    AI_NAVIGATING("AI navigating"),
    AI_READING("AI reading"),
    AI_WAITING_FOR_USER("AI waiting for user"),
    AI_COMPLETED("AI completed"),
    AI_FAILED("AI failed")
}

enum class SearchProvider(
    val displayName: String,
    val homeUrl: String,
    private val queryTemplate: String
) {
    GOOGLE("Google", "https://www.google.com/", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "https://www.bing.com/", "https://www.bing.com/search?q=%s");

    fun buildSearchUrl(encodedQuery: String): String = queryTemplate.format(encodedQuery)
}

data class BrowserPageContext(
    val url: String = "",
    val title: String = "",
    val visibleTextSnippet: String = "",
    val headings: List<String> = emptyList(),
    val links: List<String> = emptyList(),
    val isExtracted: Boolean = false,
    val isTruncated: Boolean = false,
    val isLoaded: Boolean = false,
    val capturedAtMs: Long = 0L,
    val scopeNote: String = "No page loaded yet"
)

data class BrowserTab(
    val id: String,
    val url: String = BrowserSecurityPolicy.START_PAGE_URL,
    val title: String = "Mirah Start",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isSecureHttps: Boolean = false,
    val errorMessage: String = "",
    val pageContext: BrowserPageContext = BrowserPageContext(),
    val lastAiTask: String = "",
    val updatedAtMs: Long = 0L
)

data class BrowserBookmark(
    val url: String,
    val title: String,
    val savedAtMs: Long
)

data class BrowserHistoryEntry(
    val url: String,
    val title: String,
    val visitedAtMs: Long
)

data class PendingFormConfirmation(
    val actionLabel: String,
    val summary: String,
    val targetUrl: String
)

data class BrowserUiState(
    val tabs: List<BrowserTab> = emptyList(),
    val activeTabId: String = "",
    val controlStatus: BrowserControlStatus = BrowserControlStatus.USER_CONTROLLED,
    val statusMessage: String = "",
    val aiResponse: String = "",
    val isAiAnalyzing: Boolean = false,
    val aiError: String = "",
    val bookmarks: List<BrowserBookmark> = emptyList(),
    val history: List<BrowserHistoryEntry> = emptyList(),
    val searchProvider: SearchProvider = SearchProvider.GOOGLE,
    val pendingExternalUrl: String? = null,
    val pendingFormConfirmation: PendingFormConfirmation? = null,
    val pendingDownloadUrl: String? = null,
    val findQuery: String = ""
) {
    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
}
