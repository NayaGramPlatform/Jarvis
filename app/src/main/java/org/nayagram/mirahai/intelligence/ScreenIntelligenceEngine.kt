package org.nayagram.mirahai.intelligence

import java.util.Locale

/**
 * Pure-JVM structured screen understanding engine for Mirah AI (Phase 11).
 *
 * Separates observed facts from inferred context, prevents floating PiP
 * mini-players from hijacking the active foreground app (e.g. YouTube PiP over
 * NayaGram/Telegram), resolves on-screen video targets and messaging recipients
 * (including Bengali/English honorific normalization and transliteration), and
 * tracks scroll-aware state transitions so stale targets are never reused.
 */
object ScreenIntelligenceEngine {

    enum class ScreenType {
        VIDEO_FEED,
        VIDEO_PLAYER,
        COMMENT_PANEL,
        CHAT_LIST,
        CHAT_THREAD,
        HOME_LAUNCHER,
        APP_BUILDER,
        SETTINGS,
        UNKNOWN
    }

    enum class ConfidenceLevel {
        HIGH,
        MEDIUM,
        LOW,
        UNKNOWN
    }

    enum class FactSource {
        OBSERVED,
        INFERRED,
        UNKNOWN
    }

    enum class ScrollState {
        IDLE,
        SCROLLING,
        SETTLED,
        AT_TOP,
        AT_BOTTOM,
        UNCHANGED
    }

    enum class PlaybackState {
        PLAYING,
        PAUSED,
        MINI_PLAYER,
        PIP_OVERLAY,
        STOPPED,
        UNKNOWN
    }

    enum class OpenPanel {
        PIP_MINI_PLAYER,
        IN_APP_MINI_PLAYER,
        COMMENTS,
        KEYBOARD,
        DIALOG,
        DRAWER
    }

    enum class ResolutionStatus {
        RESOLVED,
        ALREADY_PLAYING,
        AMBIGUOUS,
        NOT_FOUND
    }

    data class WindowCandidate(
        val id: Int,
        val packageName: String,
        val isApplicationType: Boolean,
        val isPipOrFloating: Boolean,
        val areaPx: Long,
        val layer: Int,
        val label: String = ""
    )

    data class WindowSelection(
        val primaryWindowId: Int?,
        val primaryPackage: String,
        val pipOverlayDetected: Boolean,
        val pipOverlayPackage: String = "",
        val pipOverlayLabel: String = ""
    )

    data class ScreenElementSummary(
        val index: Int,
        val role: String,
        val label: String,
        val position: String,
        val topPx: Int,
        val bottomPx: Int,
        val leftPx: Int,
        val rightPx: Int,
        val isClickable: Boolean,
        val isEditable: Boolean,
        val isSelected: Boolean = false,
        val isFocused: Boolean = false,
        val isChecked: Boolean = false,
        val isEnabled: Boolean = true
    )

    data class VideoCandidate(
        val index: Int,
        val title: String,
        val sourceType: String, // "full_player", "feed_card", "mini_player", "pip_overlay"
        val isPlaying: Boolean,
        val isFocused: Boolean,
        val isSelected: Boolean,
        val isPipOrMiniPlayer: Boolean,
        val confidence: ConfidenceLevel
    )

    data class ChatRowCandidate(
        val index: Int,
        val displayName: String,
        val normalizedName: String,
        val isOpenThread: Boolean,
        val confidence: ConfidenceLevel
    )

    data class ScreenContext(
        val foregroundApp: String,
        val packageName: String,
        val currentScreen: ScreenType,
        val visibleElements: List<ScreenElementSummary>,
        val selectedTarget: String?,
        val videoCandidates: List<VideoCandidate>,
        val visibleChatRows: List<ChatRowCandidate>,
        val scrollState: ScrollState,
        val playbackState: PlaybackState,
        val openPanels: Set<OpenPanel>,
        val observationTimestampMs: Long,
        val confidence: ConfidenceLevel,
        val confidenceSource: FactSource,
        val pipOverlayDetected: Boolean = false,
        val pipOverlayPackage: String = "",
        val pipOverlayLabel: String = "",
        val notes: List<String> = emptyList()
    )

    data class VideoResolution(
        val status: ResolutionStatus,
        val candidate: VideoCandidate?,
        val alternatives: List<VideoCandidate>,
        val reason: String
    )

    data class RecipientResolution(
        val status: ResolutionStatus,
        val candidate: ChatRowCandidate?,
        val alternatives: List<ChatRowCandidate>,
        val reason: String
    )

    data class ScrollTransition(
        val screenChanged: Boolean,
        val previousSignature: String,
        val newSignature: String,
        val scrollState: ScrollState,
        val invalidatedPriorTargets: Boolean,
        val note: String
    )

    private val SYSTEM_IGNORE_PACKAGES = setOf(
        "com.android.systemui",
        "android"
    )

    private val MESSAGING_PACKAGE_HINTS = listOf(
        "telegram",
        "nayagram",
        "whatsapp",
        "facebook.orca",
        "signal",
        "viber",
        "messaging",
        "mms",
        "sms",
        "imo",
        "discord",
        "slack"
    )

    private val VIDEO_PACKAGE_HINTS = listOf(
        "youtube",
        "tiktok",
        "musically",
        "vimeo",
        "mxtech",
        "vlc",
        "netflix",
        "twitch"
    )

    private val LAUNCHER_PACKAGE_HINTS = listOf(
        "launcher",
        "trebuchet",
        "home",
        "miui.home",
        "lawnchair",
        "nova"
    )

    private val APP_BUILDER_HINTS = listOf(
        "replit",
        "lovable",
        "v0",
        "bolt",
        "aistudio",
        "sketchware",
        "aide",
        "glide",
        "flutterflow"
    )

    private val SETTINGS_HINTS = listOf(
        "com.android.settings",
        "com.miui.securitycenter"
    )

    private val CHROME_VIDEO_NOISE = setOf(
        "home", "shorts", "subscriptions", "library", "you", "notifications",
        "search", "cast", "create", "all", "related", "for you", "new to you",
        "live", "music", "gaming", "share", "download", "clip", "save", "remix",
        "subscribe", "subscribed", "like", "dislike", "more", "navigate up",
        "back", "close", "dismiss", "pause", "pause video", "play", "play video", "like this video", "dislike this video", "next", "previous",
        "expand", "minimize", "mute", "unmute", "captions", "settings", "auto",
        "comments", "comment", "add a comment...", "add a comment", "top", "newest",
        "reply", "replies", "show more", "send", "post", "(no label)"
    )

    private val CHROME_CHAT_NOISE = setOf(
        "chats", "contacts", "settings", "profile", "calls", "status", "updates",
        "communities", "search", "new message", "new chat", "compose", "menu",
        "more options", "back", "navigate up", "camera", "attach", "emoji",
        "voice message", "send", "type a message", "message", "archived",
        "all chats", "unread", "groups", "channels", "bots", "stories", "(no label)"
    )

    private val HONORIFIC_TOKENS = setOf(
        "ভাই", "ভাইয়া", "ভাইয়া", "ভাইজান", "আপু", "আপা", "দাদা", "দিদি", "স্যার", "ম্যাম",
        "চাচা", "মামা", "খালা", "বন্ধু", "জনাব", "সাহেব",
        "bhai", "bhaiya", "vai", "vaiya", "apu", "apa", "bro", "brother", "sis",
        "sister", "sir", "madam", "maam", "dada", "didi", "ji", "saheb", "mr", "mrs", "ms"
    )

    private val MINI_PLAYER_REQUEST_TERMS = listOf(
        "mini", "pip", "floating", "small video", "ছোট", "ভাসমান", "মিনি"
    )

    // Common Bengali <-> Latin name token equivalence so spoken Bengali names
    // reliably match Latin-script chat rows (e.g., "ইব্রাহিম ভাই" -> "ibrahim").
    private val BENGALI_TO_LATIN_DIGRAPHS = listOf(
        "ক্ষ" to "ksh",
        "জ্ঞ" to "gy",
        "ভ" to "bh",
        "ফ" to "f",
        "থ" to "th",
        "ধ" to "dh",
        "খ" to "kh",
        "ঘ" to "gh",
        "ছ" to "ch",
        "ঝ" to "jh",
        "ঠ" to "th",
        "ঢ" to "dh",
        "শ" to "sh",
        "ষ" to "sh",
        "ড়" to "r",
        "ড়" to "r",
        "ঢ়" to "rh",
        "ঢ়" to "rh",
        "য়" to "y",
        "য়" to "y"
    )

    private val BENGALI_TO_LATIN_CHARS = mapOf(
        'অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u", 'ঊ' to "u",
        'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou", 'ঋ' to "ri",
        'ক' to "k", 'গ' to "g", 'ঙ' to "ng",
        'চ' to "ch", 'জ' to "j", 'ঞ' to "n",
        'ট' to "t", 'ড' to "d", 'ণ' to "n",
        'ত' to "t", 'দ' to "d", 'ন' to "n",
        'প' to "p", 'ব' to "b", 'ম' to "m",
        'য' to "j", 'র' to "r", 'ল' to "l", 'স' to "s", 'হ' to "h",
        'ৎ' to "t", 'ং' to "ng", 'ঃ' to "h", 'ঁ' to "",
        'া' to "a", 'ি' to "i", 'ী' to "i", 'ু' to "u", 'ূ' to "u", 'ৃ' to "ri",
        'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou", '্' to ""
    )

    /**
     * Chooses the true primary foreground application window while separating
     * any floating PiP mini-player window (e.g. YouTube PiP floating on top of
     * NayaGram/Telegram).
     */
    fun selectPrimaryWindow(
        windows: List<WindowCandidate>,
        ownPackageName: String
    ): WindowSelection {
        val valid = windows.filter {
            it.isApplicationType &&
                it.packageName.isNotBlank() &&
                it.packageName !in SYSTEM_IGNORE_PACKAGES
        }
        if (valid.isEmpty()) {
            return WindowSelection(
                primaryWindowId = null,
                primaryPackage = "",
                pipOverlayDetected = false
            )
        }

        val maxArea = valid.maxOf { it.areaPx.coerceAtLeast(1L) }
        val nonPip = valid.filter { w ->
            !w.isPipOrFloating && (w.areaPx >= (maxArea * 0.45f).toLong() || valid.none { !it.isPipOrFloating })
        }
        val pipWindows = valid.filter { w ->
            w.isPipOrFloating || (nonPip.isNotEmpty() && w.areaPx < (maxArea * 0.40f).toLong())
        }

        // Prefer non-own full-screen app when another app is underneath/foreground.
        val chosen = nonPip
            .sortedWith(
                compareByDescending<WindowCandidate> { it.areaPx }
                    .thenByDescending { it.layer }
            )
            .let { sorted ->
                sorted.firstOrNull { it.packageName != ownPackageName }
                    ?: sorted.firstOrNull()
                    ?: valid.maxByOrNull { it.areaPx }!!
            }

        val pip = pipWindows
            .filter { it.id != chosen.id }
            .maxByOrNull { it.layer }

        return WindowSelection(
            primaryWindowId = chosen.id,
            primaryPackage = chosen.packageName,
            pipOverlayDetected = pip != null,
            pipOverlayPackage = pip?.packageName.orEmpty(),
            pipOverlayLabel = pip?.label.orEmpty()
        )
    }

    fun isMessagingApp(packageName: String, appName: String): Boolean {
        val combined = "${packageName.lowercase(Locale.US)} ${appName.lowercase(Locale.US)}"
        return MESSAGING_PACKAGE_HINTS.any { combined.contains(it) }
    }

    fun isTelegramFamilyApp(packageName: String, appName: String): Boolean {
        val combined = "${packageName.lowercase(Locale.US)} ${appName.lowercase(Locale.US)}"
        return combined.contains("telegram") || combined.contains("nayagram")
    }

    fun isVideoApp(packageName: String, appName: String): Boolean {
        val combined = "${packageName.lowercase(Locale.US)} ${appName.lowercase(Locale.US)}"
        return VIDEO_PACKAGE_HINTS.any { combined.contains(it) }
    }

    fun isLauncherApp(packageName: String, appName: String): Boolean {
        val combined = "${packageName.lowercase(Locale.US)} ${appName.lowercase(Locale.US)}"
        return LAUNCHER_PACKAGE_HINTS.any { combined.contains(it) }
    }

    fun isAppBuilderApp(packageName: String, appName: String): Boolean {
        val combined = "${packageName.lowercase(Locale.US)} ${appName.lowercase(Locale.US)}"
        return APP_BUILDER_HINTS.any { combined.contains(it) }
    }

    fun isSettingsApp(packageName: String, appName: String): Boolean {
        val pkg = packageName.lowercase(Locale.US)
        val label = appName.lowercase(Locale.US)
        return SETTINGS_HINTS.any { pkg.contains(it) } || label == "settings"
    }

    /**
     * Strips Bengali and English honorifics (e.g. "ইব্রাহিম ভাই" -> "ইব্রাহিম",
     * "Ibrahim bhai" -> "ibrahim") and trims punctuation.
     */
    fun stripHonorifics(raw: String): String {
        val cleaned = raw
            .replace(Regex("""[.,!?()\[\]{}"':;/\\|<>@#$%^&*+=~`]+"""), " ")
            .trim()
        if (cleaned.isEmpty()) return ""
        val tokens = cleaned.split(Regex("""\s+""")).filter { it.isNotBlank() }
        val filtered = tokens.filterNot { it.lowercase(Locale.US) in HONORIFIC_TOKENS }
        return (if (filtered.isNotEmpty()) filtered else tokens)
            .joinToString(" ")
            .trim()
            .lowercase(Locale.US)
    }

    /** Converts Bengali text into a loose Latin phonetic skeleton for cross-script matching. */
    fun toLatinPhonetic(input: String): String {
        var working = input.trim().lowercase(Locale.US)
        if (working.isEmpty()) return ""
        for ((bn, lat) in BENGALI_TO_LATIN_DIGRAPHS) {
            working = working.replace(bn, lat)
        }
        val sb = StringBuilder(working.length)
        for (ch in working) {
            val mapped = BENGALI_TO_LATIN_CHARS[ch]
            if (mapped != null) sb.append(mapped) else sb.append(ch)
        }
        // Collapse repeated vowels/spaces for robust matching (e.g., "ibrahim" vs "ebrahim").
        return sb.toString()
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun namesMatch(requestedRaw: String, candidateRaw: String): ConfidenceLevel? {
        val reqClean = stripHonorifics(requestedRaw)
        val candClean = stripHonorifics(candidateRaw)
        if (reqClean.isEmpty() || candClean.isEmpty()) return null
        if (candClean == reqClean) return ConfidenceLevel.HIGH
        if (candClean.startsWith(reqClean) || reqClean.startsWith(candClean)) return ConfidenceLevel.HIGH
        if (candClean.contains(reqClean)) return ConfidenceLevel.MEDIUM

        val reqLat = toLatinPhonetic(reqClean)
        val candLat = toLatinPhonetic(candClean)
        if (reqLat.isNotEmpty() && candLat.isNotEmpty()) {
            if (candLat == reqLat) return ConfidenceLevel.HIGH
            if (candLat.startsWith(reqLat) || candLat.contains(reqLat)) return ConfidenceLevel.MEDIUM
            // First-word phonetic match for chat rows containing preview snippets.
            val candFirst = candLat.substringBefore(' ').substringBefore('\n')
            val reqFirst = reqLat.substringBefore(' ')
            if (reqFirst.length >= 3 && (candFirst == reqFirst || candFirst.startsWith(reqFirst))) {
                return ConfidenceLevel.MEDIUM
            }
            // Soft vowel-neutral skeleton (handles "ebrahim" <-> "ibrahim").
            val reqSkel = reqFirst.replace(Regex("""[aeiou]"""), "")
            val candSkel = candFirst.replace(Regex("""[aeiou]"""), "")
            if (reqSkel.length >= 4 && reqSkel == candSkel) {
                return ConfidenceLevel.LOW
            }
        }
        return null
    }

    fun analyze(
        packageName: String,
        appName: String,
        title: String,
        elements: List<ScreenElementSummary>,
        keyboardOpen: Boolean,
        hasProgressBar: Boolean,
        scrollableAbove: Boolean,
        scrollableBelow: Boolean,
        pipOverlayDetected: Boolean = false,
        pipOverlayPackage: String = "",
        pipOverlayLabel: String = "",
        scrollState: ScrollState = ScrollState.IDLE,
        observationTimestampMs: Long = System.currentTimeMillis()
    ): ScreenContext {
        val notes = mutableListOf<String>()
        val openPanels = linkedSetOf<OpenPanel>()
        if (keyboardOpen) openPanels.add(OpenPanel.KEYBOARD)
        if (pipOverlayDetected) {
            openPanels.add(OpenPanel.PIP_MINI_PLAYER)
            val pipApp = pipOverlayLabel.ifBlank { pipOverlayPackage.ifBlank { "floating video" } }
            notes.add("Floating PiP overlay ($pipApp) detected separately from foreground app '$appName'.")
        }

        val labelsLower = elements.map { it.label.lowercase(Locale.US) }
        val hasCommentsPanel = elements.any { el ->
            val l = el.label.lowercase(Locale.US)
            el.isEditable && (l.contains("comment") || l.contains("মন্তব্য") || l.contains("কমেন্ট"))
        } || labelsLower.any {
            it.contains("add a comment") || it.contains("মন্তব্য যোগ") || it.contains("close comments") ||
                it.contains("sort comments")
        }
        val hasPlayButton = labelsLower.any { it == "play" || it == "play video" || it.contains("চালু") }
        val hasPauseButton = labelsLower.any { it == "pause" || it == "pause video" || it.contains("বিরতি") }
        val hasMiniPlayerControls = labelsLower.any {
            it.contains("mini player") || it.contains("expand player") || it.contains("close player") ||
                it.contains("dismiss miniplayer")
        }
        val hasSubscribeOrLike = labelsLower.any {
            it == "subscribe" || it == "subscribed" || it.startsWith("like this video") ||
                it.startsWith("dislike") || it == "সাবস্ক্রাইব"
        }
        val hasMessageInput = elements.any { el ->
            el.isEditable && (
                el.label.lowercase(Locale.US).contains("message") ||
                    el.label.lowercase(Locale.US).contains("মেসেজ") ||
                    el.label.lowercase(Locale.US).contains("বার্তা") ||
                    el.position.startsWith("bottom")
                )
        }
        val hasChatTabs = labelsLower.any { it == "chats" || it == "contacts" || it == "archived" }
        val hasDialog = labelsLower.any { it == "allow" || it == "cancel" || it == "ok" || it == "deny" } &&
            elements.size <= 12

        if (hasCommentsPanel) openPanels.add(OpenPanel.COMMENTS)
        if (hasMiniPlayerControls) openPanels.add(OpenPanel.IN_APP_MINI_PLAYER)
        if (hasDialog) openPanels.add(OpenPanel.DIALOG)

        val isMessaging = isMessagingApp(packageName, appName)
        val isVideo = isVideoApp(packageName, appName)
        val isLauncher = isLauncherApp(packageName, appName)
        val isBuilder = isAppBuilderApp(packageName, appName)
        val isSettings = isSettingsApp(packageName, appName)

        val currentScreen = when {
            packageName.isBlank() && elements.isEmpty() -> ScreenType.UNKNOWN
            isVideo && hasCommentsPanel -> ScreenType.COMMENT_PANEL
            isVideo && (hasSubscribeOrLike || hasPlayButton || hasPauseButton) && !hasMiniPlayerControls -> ScreenType.VIDEO_PLAYER
            isVideo -> ScreenType.VIDEO_FEED
            isMessaging && hasMessageInput -> ScreenType.CHAT_THREAD
            isMessaging && (hasChatTabs || elements.count { it.isClickable } >= 3) -> ScreenType.CHAT_LIST
            isSettings -> ScreenType.SETTINGS
            isLauncher -> ScreenType.HOME_LAUNCHER
            isBuilder -> ScreenType.APP_BUILDER
            else -> ScreenType.UNKNOWN
        }

        val playbackState = when {
            pipOverlayDetected -> PlaybackState.PIP_OVERLAY
            hasMiniPlayerControls -> PlaybackState.MINI_PLAYER
            isVideo && currentScreen in setOf(ScreenType.VIDEO_PLAYER, ScreenType.COMMENT_PANEL) && hasPauseButton ->
                PlaybackState.PLAYING
            isVideo && currentScreen in setOf(ScreenType.VIDEO_PLAYER, ScreenType.COMMENT_PANEL) && hasPlayButton ->
                PlaybackState.PAUSED
            isVideo && currentScreen == ScreenType.VIDEO_PLAYER ->
                PlaybackState.UNKNOWN
            else -> PlaybackState.UNKNOWN
        }

        val videoCandidates = buildVideoCandidates(
            currentScreen = currentScreen,
            elements = elements,
            playbackState = playbackState,
            pipOverlayDetected = pipOverlayDetected,
            pipOverlayLabel = pipOverlayLabel.ifBlank { pipOverlayPackage }
        )

        val visibleChatRows = buildChatRows(
            isMessaging = isMessaging,
            currentScreen = currentScreen,
            title = title,
            elements = elements
        )

        val selectedTarget = elements.firstOrNull { it.isSelected }?.label
            ?: elements.firstOrNull { it.isFocused && it.label != "(no label)" }?.label
            ?: if (currentScreen == ScreenType.CHAT_THREAD && title.isNotBlank()) title else null

        val effectiveScrollState = when {
            scrollState != ScrollState.IDLE -> scrollState
            !scrollableAbove && !scrollableBelow -> ScrollState.AT_TOP
            !scrollableAbove && scrollableBelow -> ScrollState.AT_TOP
            scrollableAbove && !scrollableBelow -> ScrollState.AT_BOTTOM
            else -> ScrollState.IDLE
        }

        val (confidence, source) = when {
            packageName.isBlank() || elements.isEmpty() -> ConfidenceLevel.UNKNOWN to FactSource.UNKNOWN
            currentScreen != ScreenType.UNKNOWN && !hasProgressBar -> ConfidenceLevel.HIGH to FactSource.OBSERVED
            currentScreen != ScreenType.UNKNOWN -> ConfidenceLevel.MEDIUM to FactSource.INFERRED
            else -> ConfidenceLevel.LOW to FactSource.INFERRED
        }

        if (hasProgressBar) notes.add("Loading indicator visible; screen may still be updating.")
        if (isTelegramFamilyApp(packageName, appName)) {
            notes.add("Foreground app '$appName' is a Telegram-family messaging client.")
        }

        return ScreenContext(
            foregroundApp = appName.ifBlank { packageName },
            packageName = packageName,
            currentScreen = currentScreen,
            visibleElements = elements,
            selectedTarget = selectedTarget,
            videoCandidates = videoCandidates,
            visibleChatRows = visibleChatRows,
            scrollState = effectiveScrollState,
            playbackState = playbackState,
            openPanels = openPanels,
            observationTimestampMs = observationTimestampMs,
            confidence = confidence,
            confidenceSource = source,
            pipOverlayDetected = pipOverlayDetected,
            pipOverlayPackage = pipOverlayPackage,
            pipOverlayLabel = pipOverlayLabel,
            notes = notes
        )
    }

    private fun buildVideoCandidates(
        currentScreen: ScreenType,
        elements: List<ScreenElementSummary>,
        playbackState: PlaybackState,
        pipOverlayDetected: Boolean,
        pipOverlayLabel: String
    ): List<VideoCandidate> {
        val result = mutableListOf<VideoCandidate>()

        if (pipOverlayDetected) {
            result.add(
                VideoCandidate(
                    index = -1,
                    title = pipOverlayLabel.ifBlank { "Floating PiP video" },
                    sourceType = "pip_overlay",
                    isPlaying = true,
                    isFocused = false,
                    isSelected = false,
                    isPipOrMiniPlayer = true,
                    confidence = ConfidenceLevel.MEDIUM
                )
            )
        }

        if (currentScreen !in setOf(ScreenType.VIDEO_FEED, ScreenType.VIDEO_PLAYER, ScreenType.COMMENT_PANEL)) {
            return result
        }

        val candidates = elements.filter { el ->
            val lower = el.label.trim().lowercase(Locale.US)
            lower.length >= 8 &&
                lower !in CHROME_VIDEO_NOISE &&
                !lower.endsWith("views") &&
                !lower.startsWith("subscribe") &&
                !lower.matches(Regex("""\d+:\d+(:\d+)?""")) &&
                (el.isClickable || currentScreen == ScreenType.VIDEO_PLAYER)
        }

        candidates.take(8).forEach { el ->
            val isFullPlayerTitle = currentScreen in setOf(ScreenType.VIDEO_PLAYER, ScreenType.COMMENT_PANEL) &&
                result.none { it.sourceType == "full_player" } &&
                (el.position.startsWith("mid") || (currentScreen == ScreenType.VIDEO_PLAYER && el.topPx < 900 && !el.isClickable))
            val sourceType = when {
                isFullPlayerTitle && currentScreen in setOf(ScreenType.VIDEO_PLAYER, ScreenType.COMMENT_PANEL) -> "full_player"
                else -> "feed_card"
            }
            result.add(
                VideoCandidate(
                    index = el.index,
                    title = el.label,
                    sourceType = sourceType,
                    isPlaying = sourceType == "full_player" && playbackState == PlaybackState.PLAYING,
                    isFocused = el.isFocused,
                    isSelected = el.isSelected,
                    isPipOrMiniPlayer = false,
                    confidence = if (sourceType == "full_player") ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                )
            )
        }
        return result
    }

    private fun buildChatRows(
        isMessaging: Boolean,
        currentScreen: ScreenType,
        title: String,
        elements: List<ScreenElementSummary>
    ): List<ChatRowCandidate> {
        if (!isMessaging) return emptyList()
        val rows = mutableListOf<ChatRowCandidate>()

        if (currentScreen == ScreenType.CHAT_THREAD && title.isNotBlank()) {
            rows.add(
                ChatRowCandidate(
                    index = 0,
                    displayName = title,
                    normalizedName = stripHonorifics(title),
                    isOpenThread = true,
                    confidence = ConfidenceLevel.HIGH
                )
            )
        }

        if (currentScreen == ScreenType.CHAT_LIST) {
            elements.filter { el ->
                val lower = el.label.trim().lowercase(Locale.US)
                el.isClickable &&
                    lower.length >= 2 &&
                    lower !in CHROME_CHAT_NOISE &&
                    !el.position.startsWith("bottom-")
            }.take(24).forEach { el ->
                val firstLine = el.label.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { el.label }
                rows.add(
                    ChatRowCandidate(
                        index = el.index,
                        displayName = firstLine.take(60),
                        normalizedName = stripHonorifics(firstLine),
                        isOpenThread = false,
                        confidence = ConfidenceLevel.HIGH
                    )
                )
            }
        }
        return rows
    }

    /**
     * Resolves which video the user refers to with strict priority:
     * 1. Explicit hint match (never silently mixes PiP with feed cards)
     * 2. Focused video candidate
     * 3. Currently open full-screen video player
     * 4. Single clearly identifiable visible video card
     * 5. Ask clarification when ambiguous
     */
    fun resolveVideoTarget(context: ScreenContext, userHint: String = ""): VideoResolution {
        val hintLower = userHint.trim().lowercase(Locale.US)
        val asksForMini = MINI_PLAYER_REQUEST_TERMS.any { hintLower.contains(it) }

        if (asksForMini) {
            val mini = context.videoCandidates.firstOrNull { it.isPipOrMiniPlayer }
            return if (mini != null) {
                VideoResolution(
                    status = ResolutionStatus.RESOLVED,
                    candidate = mini,
                    alternatives = emptyList(),
                    reason = "Matched floating PiP or mini-player video '${mini.title}'."
                )
            } else {
                VideoResolution(
                    status = ResolutionStatus.NOT_FOUND,
                    candidate = null,
                    alternatives = emptyList(),
                    reason = "No floating PiP or mini-player video is currently visible."
                )
            }
        }

        val nonPip = context.videoCandidates.filterNot { it.isPipOrMiniPlayer }
        if (hintLower.isNotBlank()) {
            val matches = nonPip.filter {
                val t = it.title.lowercase(Locale.US)
                t.contains(hintLower) || hintLower.contains(t)
            }
            if (matches.size == 1) {
                val m = matches.first()
                return VideoResolution(
                    status = if (m.isPlaying) ResolutionStatus.ALREADY_PLAYING else ResolutionStatus.RESOLVED,
                    candidate = m,
                    alternatives = emptyList(),
                    reason = if (m.isPlaying) "The video '${m.title}' is already playing." else "Matched visible video '${m.title}'."
                )
            }
            if (matches.size > 1) {
                return VideoResolution(
                    status = ResolutionStatus.AMBIGUOUS,
                    candidate = null,
                    alternatives = matches,
                    reason = "Multiple visible videos match '$userHint'. Ask the user which one."
                )
            }
        }

        val selectedOrFocused = nonPip.filter { it.isSelected || it.isFocused }
        if (selectedOrFocused.size == 1) {
            val chosen = selectedOrFocused.first()
            return VideoResolution(
                status = if (chosen.isPlaying) ResolutionStatus.ALREADY_PLAYING else ResolutionStatus.RESOLVED,
                candidate = chosen,
                alternatives = emptyList(),
                reason = "Matched focused/selected video '${chosen.title}'."
            )
        }

        val fullPlayer = nonPip.firstOrNull { it.sourceType == "full_player" }
        if (fullPlayer != null) {
            return VideoResolution(
                status = if (fullPlayer.isPlaying) ResolutionStatus.ALREADY_PLAYING else ResolutionStatus.RESOLVED,
                candidate = fullPlayer,
                alternatives = emptyList(),
                reason = if (fullPlayer.isPlaying) {
                    "The video '${fullPlayer.title}' is already playing."
                } else {
                    "Identified currently open video '${fullPlayer.title}'."
                }
            )
        }

        if (nonPip.size == 1) {
            return VideoResolution(
                status = ResolutionStatus.RESOLVED,
                candidate = nonPip.first(),
                alternatives = emptyList(),
                reason = "Single clearly visible video '${nonPip.first().title}'."
            )
        }

        if (nonPip.size > 1) {
            return VideoResolution(
                status = ResolutionStatus.AMBIGUOUS,
                candidate = null,
                alternatives = nonPip.take(4),
                reason = if (context.pipOverlayDetected) {
                    "I can see ${context.foregroundApp}, a floating PiP video, and ${nonPip.size} feed videos. Ask which video the user means instead of guessing."
                } else {
                    "I can see ${context.foregroundApp}, but I cannot reliably identify which of the ${nonPip.size} visible videos you mean."
                }
            )
        }

        return VideoResolution(
            status = ResolutionStatus.NOT_FOUND,
            candidate = null,
            alternatives = emptyList(),
            reason = "No video candidate is reliably visible on the current screen."
        )
    }

    /**
     * Resolves a messaging recipient directly from the visible screen BEFORE
     * falling back to phonebook contacts. Fixes the live bug where Mirah called
     * lookup_contact("ibrahim") while "ibrahim" was visibly sitting right in
     * the NayaGram/Telegram chat list!
     */
    fun resolveVisibleRecipient(context: ScreenContext, requestedName: String): RecipientResolution {
        val cleanReq = stripHonorifics(requestedName)
        if (cleanReq.isEmpty()) {
            return RecipientResolution(
                status = ResolutionStatus.NOT_FOUND,
                candidate = null,
                alternatives = emptyList(),
                reason = "Recipient name is empty."
            )
        }

        val scored = context.visibleChatRows.mapNotNull { row ->
            val match = namesMatch(requestedName, row.displayName)
            if (match != null) row to match else null
        }

        // Priority 1: currently open individual chat thread matching name.
        val openMatches = scored.filter { it.first.isOpenThread }
        if (openMatches.size == 1) {
            val chosen = openMatches.first().first
            return RecipientResolution(
                status = ResolutionStatus.RESOLVED,
                candidate = chosen,
                alternatives = emptyList(),
                reason = "Recipient '${chosen.displayName}' is already open in the active chat thread."
            )
        }

        // Priority 2: visible chat list rows matching name.
        val highMatches = scored.filter { it.second == ConfidenceLevel.HIGH }.map { it.first }
        if (highMatches.size == 1) {
            return RecipientResolution(
                status = ResolutionStatus.RESOLVED,
                candidate = highMatches.first(),
                alternatives = emptyList(),
                reason = "Found visible chat row '${highMatches.first().displayName}' on screen."
            )
        }
        if (highMatches.size > 1) {
            return RecipientResolution(
                status = ResolutionStatus.AMBIGUOUS,
                candidate = null,
                alternatives = highMatches,
                reason = "Found ${highMatches.size} matching chats on screen for '$requestedName'. Ask which one."
            )
        }

        val allMatches = scored.map { it.first }
        if (allMatches.size == 1) {
            return RecipientResolution(
                status = ResolutionStatus.RESOLVED,
                candidate = allMatches.first(),
                alternatives = emptyList(),
                reason = "Found visible chat row '${allMatches.first().displayName}' matching '$requestedName'."
            )
        }
        if (allMatches.size > 1) {
            return RecipientResolution(
                status = ResolutionStatus.AMBIGUOUS,
                candidate = null,
                alternatives = allMatches,
                reason = "Found ${allMatches.size} possible matching chats for '$requestedName'. Ask which one."
            )
        }

        return RecipientResolution(
            status = ResolutionStatus.NOT_FOUND,
            candidate = null,
            alternatives = emptyList(),
            reason = "'$requestedName' is not currently visible in the chat list; scroll or use in-app search before phonebook fallback."
        )
    }

    fun isCommentContext(context: ScreenContext): Boolean {
        return context.currentScreen == ScreenType.COMMENT_PANEL ||
            context.currentScreen == ScreenType.VIDEO_PLAYER ||
            OpenPanel.COMMENTS in context.openPanels
    }

    fun detectScrollChange(
        previousSignature: String,
        newSignature: String,
        direction: String,
        scrollableAbove: Boolean,
        scrollableBelow: Boolean
    ): ScrollTransition {
        val changed = previousSignature != newSignature
        val state = when {
            !changed && (direction == "up") && !scrollableAbove -> ScrollState.AT_TOP
            !changed && (direction == "down") && !scrollableBelow -> ScrollState.AT_BOTTOM
            !changed -> ScrollState.UNCHANGED
            else -> ScrollState.SETTLED
        }
        val note = when (state) {
            ScrollState.SETTLED -> "Screen scrolled and refreshed; previous element indices and cursor targets are invalidated."
            ScrollState.AT_TOP -> "Already at the top of the scrollable area."
            ScrollState.AT_BOTTOM -> "Already at the bottom of the scrollable area."
            else -> "Screen did not visibly change after scroll; check whether a floating overlay intercepted the gesture or retry on the main list."
        }
        return ScrollTransition(
            screenChanged = changed,
            previousSignature = previousSignature,
            newSignature = newSignature,
            scrollState = state,
            invalidatedPriorTargets = changed,
            note = note
        )
    }

    fun explainError(errorCode: String, context: ScreenContext? = null): String = when (errorCode) {
        "ambiguous_video" -> {
            val app = context?.foregroundApp?.ifBlank { "the video app" } ?: "the video app"
            "I can see $app, but I cannot reliably identify which video you mean."
        }
        "already_playing" -> "The video is already playing."
        "two_contacts" -> "I found two matching contacts. Please tell me which one you want to message."
        "chat_open_not_sent" -> "The chat is open, but the message has not been sent."
        "screen_changed" -> "The screen changed — refreshing context before continuing."
        "accessibility_disabled" -> "Screen control access is turned off, so I cannot inspect what is on screen right now."
        "no_screen" -> "I cannot read the active screen right now. Please bring the app into focus and try again."
        else -> "I could not reliably complete that step on the current screen."
    }
}
