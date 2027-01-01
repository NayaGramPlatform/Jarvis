package org.nayagram.mirahai.ui.browser

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.nayagram.mirahai.browser.AiBrowserEngine
import org.nayagram.mirahai.browser.BrowserControlStatus
import org.nayagram.mirahai.browser.BrowserSecurityPolicy
import org.nayagram.mirahai.browser.BrowserStorage
import org.nayagram.mirahai.browser.SearchProvider
import org.nayagram.mirahai.browser.WebActionRegistry
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.BrandTypography
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.firebase.DirectGeminiChatClient
import org.nayagram.mirahai.firebase.GeminiApiException
import org.nayagram.mirahai.firebase.GeminiModelPolicy
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

private data class StartShortcut(val label: String, val url: String, val accent: Long)

private val START_SHORTCUTS = listOf(
    StartShortcut("Google", "https://www.google.com/", 0xFF2563EB),
    StartShortcut("YouTube", "https://m.youtube.com/", 0xFFEF4444),
    StartShortcut("Wikipedia", "https://en.m.wikipedia.org/", 0xFF0EA5E9),
    StartShortcut("BBC Bangla", "https://www.bbc.com/bengali", 0xFF10B981),
    StartShortcut("GitHub", "https://github.com/", 0xFF6366F1),
    StartShortcut("Dollar Rate", "today USD to BDT dollar rate", 0xFF06B6D4)
)

/**
 * Integrated In-App AI Browser (Phases 14 & 15).
 *
 * Security & lifecycle invariants:
 * - Safe Browsing enabled on API 26+.
 * - Zero @JavascriptInterface bridges; untrusted pages cannot invoke app code.
 * - File, content, universal file URL, mixed-content, and geolocation access disabled.
 * - SSL errors always call handler.cancel() — never bypassed.
 * - External schemes (mailto:/tel:/sms:) and downloads require explicit user confirmation.
 * - Per-tab WebView instances are cleanly destroyed on tab close and screen disposal.
 */
@Composable
fun AiBrowserScreen(
    engine: AiBrowserEngine,
    storage: BrowserStorage,
    prefs: JarvisPreferences,
    selectedPersona: AssistantPersona,
    hasApiKey: Boolean,
    onOpenApiKey: () -> Unit,
    onBack: () -> Unit,
    onActivityEvent: ((title: String, detail: String, isError: Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val palette = LocalJarvisPalette.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val uiState by engine.stateFlow.collectAsState()
    val activeTab = uiState.activeTab
    val shortPersona = BrandTypography.shortFirstName(selectedPersona.displayName)

    var addressText by remember { mutableStateOf("") }
    var showAiPanel by remember { mutableStateOf(false) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showLibrarySheet by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var aiQuestion by remember { mutableStateOf("") }
    var findInput by remember { mutableStateOf("") }
    var toastNote by remember { mutableStateOf("") }

    val webViews = remember { mutableStateMapOf<String, WebView>() }

    // Keep omnibox synced when switching tabs or finishing page load.
    LaunchedEffect(activeTab?.id, activeTab?.url) {
        val url = activeTab?.url.orEmpty()
        addressText = if (url == BrowserSecurityPolicy.START_PAGE_URL) "" else url
    }

    // Persist bookmarks, history, and search provider cleanly.
    LaunchedEffect(uiState.bookmarks) { storage.saveBookmarks(uiState.bookmarks) }
    LaunchedEffect(uiState.history) { storage.saveHistory(uiState.history) }
    LaunchedEffect(uiState.searchProvider) { storage.saveSearchProvider(uiState.searchProvider) }

    LaunchedEffect(toastNote) {
        if (toastNote.isNotBlank()) {
            delay(2_200L)
            toastNote = ""
        }
    }

    // Cleanup closed tab WebViews automatically.
    LaunchedEffect(uiState.tabs.map { it.id }) {
        val liveIds = uiState.tabs.map { it.id }.toSet()
        val staleIds = webViews.keys.filter { it !in liveIds }
        staleIds.forEach { id ->
            webViews.remove(id)?.let { wv ->
                runCatching {
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.stopLoading()
                    wv.destroy()
                }
            }
        }
    }

    // Destroy all WebViews cleanly on screen disposal to prevent leaks.
    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { wv ->
                runCatching {
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.stopLoading()
                    wv.destroy()
                }
            }
            webViews.clear()
        }
    }

    fun extractContextFromWebView(tabId: String, wv: WebView) {
        val js = """
            (function() {
              try {
                var txt = (document.body && document.body.innerText) ? document.body.innerText.slice(0, 6500) : "";
                var hs = Array.from(document.querySelectorAll("h1,h2,h3")).slice(0, 10)
                  .map(function(el) { return (el.innerText || "").trim(); }).filter(Boolean);
                var ls = Array.from(document.querySelectorAll("a[href]")).slice(0, 12)
                  .map(function(el) { return (el.innerText || "").trim(); }).filter(Boolean);
                return JSON.stringify({text: txt, headings: hs, links: ls});
              } catch (e) {
                return JSON.stringify({text: "", headings: [], links: []});
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { rawJson ->
            if (rawJson.isNullOrBlank() || rawJson == "null") return@evaluateJavascript
            runCatching {
                val unquoted = org.json.JSONTokener(rawJson).nextValue() as? String ?: return@evaluateJavascript
                val obj = JSONObject(unquoted)
                val text = obj.optString("text", "")
                val headingsArr = obj.optJSONArray("headings")
                val linksArr = obj.optJSONArray("links")
                val headings = buildList {
                    if (headingsArr != null) {
                        for (i in 0 until headingsArr.length()) {
                            headingsArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                val links = buildList {
                    if (linksArr != null) {
                        for (i in 0 until linksArr.length()) {
                            linksArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                engine.updatePageContext(tabId, text, headings, links)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun getOrCreateWebView(tabId: String, desktopMode: Boolean): WebView {
        webViews[tabId]?.let { existing ->
            existing.settings.userAgentString = if (desktopMode) {
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            } else null
            return existing
        }
        val wv = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                setGeolocationEnabled(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
                userAgentString = if (desktopMode) {
                    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                } else null
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    engine.onUserTakeover("You control the browser")
                }
                false
            }

            setDownloadListener { url, _, _, _, _ ->
                if (BrowserSecurityPolicy.normalizeSafeWebUrl(url) != null) {
                    engine.setPendingDownloadUrl(url)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    engine.updateTabProgress(tabId, newProgress, isLoading = newProgress < 100)
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url?.toString().orEmpty()
                    return when (BrowserSecurityPolicy.classifyNavigation(url)) {
                        BrowserSecurityPolicy.NavigationDecision.ALLOW_IN_APP -> false
                        BrowserSecurityPolicy.NavigationDecision.PROMPT_EXTERNAL -> {
                            engine.setPendingExternalUrl(url)
                            true
                        }
                        BrowserSecurityPolicy.NavigationDecision.BLOCK -> {
                            toastNote = "Blocked unsafe link scheme"
                            onActivityEvent?.invoke("Blocked unsafe link", url.take(60), true)
                            true
                        }
                    }
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val safeUrl = url.orEmpty()
                    engine.onPageStarted(
                        tabId = tabId,
                        url = safeUrl,
                        canBack = view?.canGoBack() == true,
                        canForward = view?.canGoForward() == true
                    )
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val safeUrl = url.orEmpty()
                    val title = view?.title.orEmpty()
                    engine.onPageFinished(
                        tabId = tabId,
                        url = safeUrl,
                        title = title,
                        canBack = view?.canGoBack() == true,
                        canForward = view?.canGoForward() == true
                    )
                    if (view != null && safeUrl != BrowserSecurityPolicy.START_PAGE_URL && safeUrl != "about:blank") {
                        extractContextFromWebView(tabId, view)
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        val desc = error?.description?.toString().orEmpty().ifBlank { "Connection error" }
                        engine.onPageError(tabId, desc)
                        onActivityEvent?.invoke("Browser load failed", desc, true)
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    // STRICT SECURITY: Never bypass invalid SSL certificates.
                    handler?.cancel()
                    engine.onPageError(tabId, "Blocked insecure SSL certificate for your safety.")
                    onActivityEvent?.invoke("SSL certificate blocked", "Refused insecure connection", true)
                }
            }
        }
        webViews[tabId] = wv
        return wv
    }

    // Consume engine commands cleanly for the matching tab only.
    LaunchedEffect(engine) {
        engine.commands.collect { cmd ->
            when (cmd) {
                is AiBrowserEngine.BrowserCommand.LoadUrl -> {
                    val tab = engine.stateFlow.value.tabs.firstOrNull { it.id == cmd.tabId }
                    val wv = getOrCreateWebView(cmd.tabId, tab?.isDesktopMode == true)
                    wv.loadUrl(cmd.url)
                }
                is AiBrowserEngine.BrowserCommand.GoBack -> webViews[cmd.tabId]?.let { if (it.canGoBack()) it.goBack() }
                is AiBrowserEngine.BrowserCommand.GoForward -> webViews[cmd.tabId]?.let { if (it.canGoForward()) it.goForward() }
                is AiBrowserEngine.BrowserCommand.Reload -> webViews[cmd.tabId]?.reload()
                is AiBrowserEngine.BrowserCommand.Stop -> webViews[cmd.tabId]?.stopLoading()
                is AiBrowserEngine.BrowserCommand.Scroll -> webViews[cmd.tabId]?.let { wv ->
                    wv.scrollBy(0, (wv.height * 0.72f * cmd.direction).toInt())
                }
                is AiBrowserEngine.BrowserCommand.FindInPage -> webViews[cmd.tabId]?.let { wv ->
                    if (cmd.query.isBlank()) wv.clearMatches() else wv.findAllAsync(cmd.query)
                }
                is AiBrowserEngine.BrowserCommand.ExtractPageContext -> webViews[cmd.tabId]?.let { wv ->
                    extractContextFromWebView(cmd.tabId, wv)
                }
                is AiBrowserEngine.BrowserCommand.SetDesktopMode -> webViews[cmd.tabId]?.let { wv ->
                    wv.settings.userAgentString = if (cmd.desktop) {
                        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                    } else null
                    wv.reload()
                }
                AiBrowserEngine.BrowserCommand.ClearWebData -> {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    WebStorage.getInstance().deleteAllData()
                    webViews.values.forEach { wv ->
                        wv.clearCache(true)
                        wv.clearHistory()
                    }
                    storage.clearHistory()
                }
            }
        }
    }

    fun submitAddressOrCommand(raw: String) {
        focusManager.clearFocus()
        val forbidden = WebActionRegistry.checkForbiddenRequest(raw)
        if (forbidden != null) {
            showAiPanel = true
            engine.setAiAnalyzing(false, response = forbidden)
            onActivityEvent?.invoke("Unsafe web request blocked", raw.take(60), true)
            return
        }
        val direct = WebActionRegistry.parseDirectCommand(raw)
        if (direct != null) {
            val (type, arg) = direct
            if (type == WebActionRegistry.WebActionType.READ_SUMMARIZE) {
                showAiPanel = true
                aiQuestion = arg
            } else {
                engine.executeAction(type, arg, fromAi = true)
            }
            return
        }
        engine.navigate(raw, fromAi = false)
    }

    fun askAiAboutCurrentPage(questionOverride: String? = null) {
        val tab = activeTab ?: return
        val promptText = (questionOverride ?: aiQuestion).trim().ifBlank {
            if (prefs.getLanguage().startsWith("bn", ignoreCase = true)) {
                "এই পেজের মূল তথ্যগুলো সংক্ষেপে বাংলায় বুঝিয়ে দাও।"
            } else {
                "Summarize the main points currently visible on this page."
            }
        }
        val forbidden = WebActionRegistry.checkForbiddenRequest(promptText)
        if (forbidden != null) {
            showAiPanel = true
            engine.setAiAnalyzing(false, response = forbidden)
            return
        }
        val apiKey = prefs.getApiKey()
        if (apiKey.isNullOrBlank()) {
            showAiPanel = true
            engine.setAiAnalyzing(false, error = "Add your Gemini API key in Settings to summarize webpages.")
            return
        }
        showAiPanel = true
        engine.setAiAnalyzing(true, response = "")
        onActivityEvent?.invoke("Reading webpage", tab.title.ifBlank { tab.url }.take(60), false)
        val wv = webViews[tab.id]
        if (wv != null) extractContextFromWebView(tab.id, wv)
        scope.launch {
            delay(280L)
            val refreshed = engine.stateFlow.value.activeTab ?: tab
            try {
                val reply = DirectGeminiChatClient.generateReply(
                    apiKey = apiKey,
                    systemPrompt = engine.buildAssistantSystemPrompt(selectedPersona),
                    history = emptyList(),
                    prompt = engine.buildAssistantUserPrompt(promptText, refreshed)
                )
                engine.setAiAnalyzing(false, response = reply.ifBlank { "No summary returned for this page." })
                onActivityEvent?.invoke("Webpage summary ready", refreshed.title.take(60), false)
            } catch (ge: GeminiApiException) {
                val friendly = GeminiModelPolicy.formatFriendlyError(
                    httpCode = ge.httpCode,
                    apiMessage = ge.apiMessage,
                    preferBengali = prefs.getLanguage().startsWith("bn", ignoreCase = true)
                )
                engine.setAiAnalyzing(false, error = friendly)
                onActivityEvent?.invoke("Webpage analysis failed", "HTTP ${ge.httpCode}", true)
            } catch (e: Exception) {
                val msg = GeminiModelPolicy.redactSecrets(e.message.orEmpty())
                val friendly = GeminiModelPolicy.formatFriendlyError(
                    httpCode = null,
                    apiMessage = msg,
                    preferBengali = prefs.getLanguage().startsWith("bn", ignoreCase = true)
                )
                engine.setAiAnalyzing(false, error = friendly)
                onActivityEvent?.invoke("Webpage analysis failed", msg.take(60).ifBlank { "network error" }, true)
            }
        }
    }

    val statusColor = when (uiState.controlStatus) {
        BrowserControlStatus.USER_CONTROLLED -> Color(0xFF10B981)
        BrowserControlStatus.AI_PREPARING -> Color(0xFF8B5CF6)
        BrowserControlStatus.AI_NAVIGATING -> Color(0xFF0EA5E9)
        BrowserControlStatus.AI_READING -> Color(0xFF06B6D4)
        BrowserControlStatus.AI_WAITING_FOR_USER -> Color(0xFFF59E0B)
        BrowserControlStatus.AI_COMPLETED -> Color(0xFF10B981)
        BrowserControlStatus.AI_FAILED -> Color(0xFFEF4444)
    }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
        ) {
            // ── Top Address Bar ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrowserIconChip(label = "Back to Home", text = "←", onClick = onBack)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(if (palette.isDark) Color(0xE60F1F3A) else Color(0xF5FFFFFF))
                        .border(1.2.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(JarvisRadii.pill))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isHttps = activeTab?.isSecureHttps == true
                        Text(
                            text = if (activeTab?.url == BrowserSecurityPolicy.START_PAGE_URL) "✦" else if (isHttps) "🔒" else "○",
                            fontSize = 13.sp,
                            color = if (isHttps) Color(0xFF10B981) else palette.muted
                        )
                        BasicTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = palette.primary, fontSize = 14.sp),
                            cursorBrush = SolidColor(palette.cyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { submitAddressOrCommand(addressText) }),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (addressText.isEmpty()) {
                                    Text(
                                        text = "Search or enter URL…",
                                        color = palette.muted,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                inner()
                            }
                        )
                        if (addressText.isNotEmpty()) {
                            Text(
                                text = "✕",
                                color = palette.muted,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { addressText = "" }
                                    .padding(6.dp)
                            )
                        }
                    }
                }

                BrowserIconChip(
                    label = if (activeTab?.isLoading == true) "Stop loading" else "Reload page",
                    text = if (activeTab?.isLoading == true) "✕" else "↻",
                    onClick = {
                        if (activeTab?.isLoading == true) engine.stopLoading() else engine.reload(false)
                    }
                )

                Box {
                    BrowserIconChip(label = "Browser menu", text = "⋮", onClick = { showOverflowMenu = true })
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (uiState.bookmarks.any { it.url == activeTab?.url }) "Remove Bookmark" else "Bookmark Page") },
                            onClick = {
                                showOverflowMenu = false
                                val added = engine.toggleBookmarkCurrent()
                                toastNote = if (added) "Bookmark saved" else "Bookmark removed"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Bookmarks & History") },
                            onClick = { showOverflowMenu = false; showLibrarySheet = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Find in Page") },
                            onClick = { showOverflowMenu = false; showFindBar = !showFindBar }
                        )
                        DropdownMenuItem(
                            text = { Text(if (activeTab?.isDesktopMode == true) "Mobile Site" else "Desktop Site") },
                            onClick = { showOverflowMenu = false; engine.toggleDesktopMode() }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy URL") },
                            onClick = {
                                showOverflowMenu = false
                                val url = activeTab?.url.orEmpty()
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("URL", url))
                                toastNote = "Link copied"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Share URL") },
                            onClick = {
                                showOverflowMenu = false
                                val url = activeTab?.url.orEmpty()
                                if (BrowserSecurityPolicy.normalizeSafeWebUrl(url) != null) {
                                    runCatching {
                                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, url)
                                        }, "Share Link"))
                                    }
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Search: ${uiState.searchProvider.displayName}") },
                            onClick = {
                                showOverflowMenu = false
                                val next = SearchProvider.entries[(uiState.searchProvider.ordinal + 1) % SearchProvider.entries.size]
                                engine.setSearchProvider(next)
                                toastNote = "Search engine: ${next.displayName}"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear Browsing Data") },
                            onClick = {
                                showOverflowMenu = false
                                engine.clearHistoryAndData()
                                toastNote = "History & cache cleared"
                            }
                        )
                    }
                }
            }

            // ── Status & Takeover Strip ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                Text(
                    text = "${uiState.controlStatus.displayLabel}${if (uiState.statusMessage.isNotBlank()) " · ${uiState.statusMessage}" else ""}",
                    color = palette.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val currentUrl = activeTab?.url.orEmpty()
                if (BrowserSecurityPolicy.isSignInOrCaptchaUrl(currentUrl)) {
                    Text(
                        text = "Open externally",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (uiState.controlStatus != BrowserControlStatus.USER_CONTROLLED) {
                    Text(
                        text = "Take control",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { engine.onUserTakeover("You took control") }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // ── Progress Bar ──
            if (activeTab?.isLoading == true && activeTab.progress in 1..99) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(palette.cyan.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(activeTab.progress / 100f)
                            .height(3.dp)
                            .background(palette.accent)
                    )
                }
            }

            // ── Find in Page Bar ──
            AnimatedVisibility(visible = showFindBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = findInput,
                        onValueChange = {
                            findInput = it
                            engine.findInPage(it)
                        },
                        singleLine = true,
                        placeholder = { Text("Find on page…", fontSize = 13.sp) },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.cyan,
                            unfocusedBorderColor = palette.primary.copy(alpha = 0.25f)
                        )
                    )
                    Text(
                        text = "Done",
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showFindBar = false
                                findInput = ""
                                engine.findInPage("")
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            // ── External Link Confirmation ──
            uiState.pendingExternalUrl?.let { extUrl ->
                ConfirmationStrip(
                    title = "Open external link outside Mirah AI?",
                    detail = extUrl,
                    confirmLabel = "Open",
                    onCancel = { engine.setPendingExternalUrl(null) },
                    onConfirm = {
                        engine.setPendingExternalUrl(null)
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(extUrl))) }
                            .onFailure { toastNote = "No app available for this link" }
                    }
                )
            }

            // ── Download Confirmation ──
            uiState.pendingDownloadUrl?.let { dlUrl ->
                ConfirmationStrip(
                    title = "Download file from this website?",
                    detail = dlUrl,
                    confirmLabel = "Open in Browser",
                    onCancel = { engine.setPendingDownloadUrl(null) },
                    onConfirm = {
                        engine.setPendingDownloadUrl(null)
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dlUrl))) }
                    }
                )
            }

            // ── Sensitive Form Action Confirmation ──
            uiState.pendingFormConfirmation?.let { formReq ->
                val detailText = buildString {
                    if (formReq.summary.isNotBlank()) append(formReq.summary.trim())
                    if (formReq.targetUrl.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(formReq.targetUrl.trim())
                    }
                }.ifBlank { "Review before continuing." }
                ConfirmationStrip(
                    title = formReq.actionLabel.ifBlank { "Confirm form action?" },
                    detail = detailText,
                    confirmLabel = "Allow",
                    onCancel = {
                        val consumed = engine.consumePendingFormConfirmation() ?: return@ConfirmationStrip
                        onActivityEvent?.invoke(
                            "Form action cancelled",
                            consumed.actionLabel.ifBlank { "Sensitive form" }.take(60),
                            false
                        )
                    },
                    onConfirm = {
                        val consumed = engine.consumePendingFormConfirmation() ?: return@ConfirmationStrip
                        val target = consumed.targetUrl.trim()
                        if (target.isEmpty()) {
                            onActivityEvent?.invoke(
                                "Form action confirmed",
                                consumed.actionLabel.ifBlank { "Sensitive form" }.take(60),
                                false
                            )
                        } else when (BrowserSecurityPolicy.classifyNavigation(target)) {
                            BrowserSecurityPolicy.NavigationDecision.ALLOW_IN_APP -> {
                                val navResult = engine.navigate(target, fromAi = false)
                                if (navResult is BrowserSecurityPolicy.ResolvedInput.Rejected) {
                                    toastNote = navResult.reason
                                    onActivityEvent?.invoke(
                                        "Form navigation rejected",
                                        navResult.reason.take(60),
                                        true
                                    )
                                } else {
                                    onActivityEvent?.invoke(
                                        "Form action confirmed",
                                        BrowserSecurityPolicy.extractHostDisplay(target),
                                        false
                                    )
                                }
                            }
                            else -> {
                                toastNote = "Blocked unsafe form target address"
                                onActivityEvent?.invoke(
                                    "Unsafe form target blocked",
                                    target.take(60),
                                    true
                                )
                            }
                        }
                    }
                )
            }

            // ── Main Content: Start Page or Isolated Per-Tab WebView ──
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (activeTab == null || activeTab.url == BrowserSecurityPolicy.START_PAGE_URL) {
                    StartPageContent(
                        shortPersona = shortPersona,
                        searchProvider = uiState.searchProvider,
                        bookmarksCount = uiState.bookmarks.size,
                        onShortcutClick = { shortcut -> submitAddressOrCommand(shortcut.url) },
                        onOpenLibrary = { showLibrarySheet = true },
                        onAskAi = { showAiPanel = true }
                    )
                } else {
                    if (activeTab.errorMessage.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Could not load page",
                                color = palette.primary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = activeTab.errorMessage,
                                color = palette.muted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Retry",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(JarvisRadii.pill))
                                    .background(palette.accent)
                                    .clickable { engine.reload(false) }
                                    .padding(horizontal = 24.dp, vertical = 12.dp)
                            )
                        }
                    } else {
                        key(activeTab.id) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = {
                                    val wv = getOrCreateWebView(activeTab.id, activeTab.isDesktopMode)
                                    (wv.parent as? ViewGroup)?.removeView(wv)
                                    if (wv.url.isNullOrBlank() && activeTab.url != BrowserSecurityPolicy.START_PAGE_URL) {
                                        wv.loadUrl(activeTab.url)
                                    }
                                    wv
                                },
                                update = { wv ->
                                    if (wv.url.isNullOrBlank() && activeTab.url != BrowserSecurityPolicy.START_PAGE_URL) {
                                        wv.loadUrl(activeTab.url)
                                    }
                                }
                            )
                        }
                    }
                }

                if (toastNote.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(Color(0xE60F172A))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(toastNote, color = Color.White, fontSize = 12.sp)
                    }
                }
            }

            // ── Expandable AI Assistant Panel ──
            AnimatedVisibility(visible = showAiPanel) {
                MirahGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = 12.dp
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$shortPersona Web Agent",
                                color = palette.primary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Close",
                                color = palette.muted,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clickable { showAiPanel = false }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        activeTab?.pageContext?.scopeNote?.takeIf { it.isNotBlank() }?.let { note ->
                            Text(text = note, color = palette.muted, fontSize = 11.sp)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "Summarize",
                                "বাংলায় ব্যাখ্যা করো",
                                "Key points",
                                "New tab"
                            ).forEach { chip ->
                                Text(
                                    text = chip,
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(JarvisRadii.pill))
                                        .background(palette.cyan.copy(alpha = 0.14f))
                                        .clickable {
                                            if (chip == "New tab") engine.newTab()
                                            else askAiAboutCurrentPage(chip)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = aiQuestion,
                                onValueChange = { aiQuestion = it },
                                singleLine = true,
                                placeholder = { Text("Ask about this page…", fontSize = 13.sp) },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.cyan,
                                    unfocusedBorderColor = palette.primary.copy(alpha = 0.22f)
                                )
                            )
                            Text(
                                text = "Ask",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent)
                                    .clickable {
                                        if (!hasApiKey) onOpenApiKey() else askAiAboutCurrentPage()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                        if (uiState.isAiAnalyzing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                                Text("Reading visible webpage…", color = palette.muted, fontSize = 12.sp)
                            }
                        } else if (uiState.aiError.isNotBlank()) {
                            Text(uiState.aiError, color = Color(0xFFEF4444), fontSize = 12.sp)
                        } else if (uiState.aiResponse.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 150.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(uiState.aiResponse, color = palette.primary, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                }
            }

            // ── Tabs Sheet ──
            AnimatedVisibility(visible = showTabsSheet) {
                MirahGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = 12.dp
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Open Tabs (${uiState.tabs.size})", color = palette.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    "+ New",
                                    color = palette.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.clickable { engine.newTab(); showTabsSheet = false }
                                )
                                Text(
                                    "Close",
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.clickable { showTabsSheet = false }
                                )
                            }
                        }
                        uiState.tabs.forEach { tab ->
                            val isActive = tab.id == activeTab?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isActive) palette.cyan.copy(alpha = 0.16f) else Color.Transparent)
                                    .clickable { engine.switchTab(tab.id); showTabsSheet = false }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tab.title, color = palette.primary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(tab.url, color = palette.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    "✕",
                                    color = palette.muted,
                                    modifier = Modifier
                                        .clickable { engine.closeTab(tab.id) }
                                        .padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ── Bookmarks & History Sheet ──
            AnimatedVisibility(visible = showLibrarySheet) {
                MirahGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = 12.dp
                ) {
                    Column(
                        modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Bookmarks & History", color = palette.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Close", color = palette.muted, fontSize = 12.sp, modifier = Modifier.clickable { showLibrarySheet = false })
                        }
                        if (uiState.bookmarks.isNotEmpty()) {
                            Text("Bookmarks", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            uiState.bookmarks.take(8).forEach { b ->
                                Text(
                                    text = "★ ${b.title}",
                                    color = palette.primary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showLibrarySheet = false; engine.navigate(b.url, false) }
                                        .padding(vertical = 4.dp)
                                )
                            }
                        }
                        if (uiState.history.isNotEmpty()) {
                            Text("Recent", color = palette.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            uiState.history.take(10).forEach { h ->
                                Text(
                                    text = h.title,
                                    color = palette.primary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showLibrarySheet = false; engine.navigate(h.url, false) }
                                        .padding(vertical = 4.dp)
                                )
                            }
                        } else if (uiState.bookmarks.isEmpty()) {
                            Text("No bookmarks or history yet.", color = palette.muted, fontSize = 12.sp)
                        }
                    }
                }
            }

            // ── Bottom Navigation Bar ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (palette.isDark) Color(0xF00B162C) else Color(0xF5FFFFFF))
                    .border(0.5.dp, palette.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavItem(
                    label = "Back",
                    enabled = activeTab?.canGoBack == true,
                    onClick = { engine.goBack(false) }
                )
                BottomNavItem(
                    label = "Forward",
                    enabled = activeTab?.canGoForward == true,
                    onClick = { engine.goForward(false) }
                )
                BottomNavItem(
                    label = "Home",
                    enabled = true,
                    onClick = { engine.navigate(BrowserSecurityPolicy.START_PAGE_URL, false) }
                )
                BottomNavItem(
                    label = "AI",
                    enabled = true,
                    highlight = showAiPanel,
                    onClick = { showAiPanel = !showAiPanel; showTabsSheet = false; showLibrarySheet = false }
                )
                BottomNavItem(
                    label = "Tabs (${uiState.tabs.size})",
                    enabled = true,
                    highlight = showTabsSheet,
                    onClick = { showTabsSheet = !showTabsSheet; showAiPanel = false; showLibrarySheet = false }
                )
            }
        }
    }
}

@Composable
private fun StartPageContent(
    shortPersona: String,
    searchProvider: SearchProvider,
    bookmarksCount: Int,
    onShortcutClick: (StartShortcut) -> Unit,
    onOpenLibrary: () -> Unit,
    onAskAi: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "$shortPersona AI Browser",
            color = palette.primary,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "Private in-app browsing with ${searchProvider.displayName} · Safe Browsing enabled",
            color = palette.muted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )

        // Clean 2×3 shortcut grid
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            START_SHORTCUTS.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { sc ->
                        MirahGlassCard(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button) { onShortcutClick(sc) },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = 12.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(sc.accent))
                                )
                                Text(
                                    text = sc.label,
                                    color = palette.primary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MirahGlassCard(
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClick = onAskAi),
                shape = RoundedCornerShape(16.dp),
                contentPadding = 14.dp
            ) {
                Text(
                    text = "Ask $shortPersona",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            MirahGlassCard(
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClick = onOpenLibrary),
                shape = RoundedCornerShape(16.dp),
                contentPadding = 14.dp
            ) {
                Text(
                    text = "Bookmarks ($bookmarksCount)",
                    color = palette.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ConfirmationStrip(
    title: String,
    detail: String,
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    MirahGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = 10.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = palette.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = palette.muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Cancel",
                    color = palette.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onCancel).padding(horizontal = 10.dp, vertical = 6.dp)
                )
                Text(
                    confirmLabel,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accent)
                        .clickable(onClick = onConfirm)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun BrowserIconChip(label: String, text: String, onClick: () -> Unit) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (palette.isDark) Color(0xCC112445) else Color(0xECFFFFFF))
            .border(1.dp, palette.primary.copy(alpha = 0.14f), CircleShape)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = palette.primary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    enabled: Boolean,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Text(
        text = label,
        color = when {
            highlight -> palette.accent
            enabled -> palette.primary
            else -> palette.muted.copy(alpha = 0.45f)
        },
        fontSize = 12.sp,
        fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    )
}
