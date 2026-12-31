package org.nayagram.mirahai.agent

/**
 * Structured, Android-independent registry of all supported device actions,
 * their parameters, required permissions, risk level, timeout budget, and
 * verification rules.
 *
 * Keeps action metadata canonical across planning, dispatch, confirmation,
 * capability diagnostics, and unit tests.
 */
data class AndroidActionParameter(
    val name: String,
    val type: String,
    val required: Boolean,
    val description: String,
    val allowedValues: List<String> = emptyList()
)

data class AndroidActionDescriptor(
    val name: String,
    val category: String,
    val description: String,
    val parameters: List<AndroidActionParameter>,
    val requiredPermissions: List<String>,
    val risk: AgentActionRisk,
    val timeoutMs: Long,
    val idempotency: ActionIdempotencyClass,
    val verificationContract: String
)

enum class PlannedIntentType {
    PLAY_VIDEO,
    PLAY_MUSIC,
    MEDIA_CONTROL,
    PREPARE_MESSAGE,
    CALL_CONTACT,
    OPEN_SETTINGS,
    SET_VOLUME,
    SET_FLASHLIGHT,
    SET_ALARM,
    SET_TIMER,
    LOOKUP_CONTACT,
    SEARCH_WEB,
    PREPARE_COMMENT,
    OPEN_RECENT_ACTIVITY,
    OPEN_APP,
    OPEN_URL,
    INSPECT_SCREEN,
    CONVERSATION
}

data class PlannedAction(
    val intent: PlannedIntentType,
    val toolName: String?,
    val arguments: Map<String, String>,
    val requiresExplicitConfirmation: Boolean,
    val executionNote: String
)

object AndroidActionRegistry {
    const val DEFAULT_TIMEOUT_MS = 8_000L

    val ACTIONS: List<AndroidActionDescriptor> = listOf(
        AndroidActionDescriptor(
            name = "inspect_screen",
            category = "Screen",
            description = "Inspect labeled interactive elements on the current screen.",
            parameters = emptyList(),
            requiredPermissions = listOf("BIND_ACCESSIBILITY_SERVICE"),
            risk = AgentActionRisk.READ_ONLY_LOCAL,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.READ_ONLY,
            verificationContract = "Returns observed element snapshot from the active window."
        ),
        AndroidActionDescriptor(
            name = "tap",
            category = "Screen",
            description = "Tap or long-press an element from the latest inspect_screen snapshot.",
            parameters = listOf(
                AndroidActionParameter("number", "integer", true, "1-based element number"),
                AndroidActionParameter("label", "string", true, "Exact visible element label"),
                AndroidActionParameter("mode", "string", false, "tap or long_press", listOf("tap", "long_press"))
            ),
            requiredPermissions = listOf("BIND_ACCESSIBILITY_SERVICE"),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.NON_IDEMPOTENT,
            verificationContract = "Reports observed screen_changed/toggle state; never assumes success without evidence."
        ),
        AndroidActionDescriptor(
            name = "type_text",
            category = "Screen",
            description = "Type text into an editable field on screen.",
            parameters = listOf(
                AndroidActionParameter("number", "integer", true, "1-based element number"),
                AndroidActionParameter("label", "string", true, "Exact field label"),
                AndroidActionParameter("text", "string", true, "Text to type"),
                AndroidActionParameter("submit", "boolean", false, "Submit after typing"),
                AndroidActionParameter("clear_first", "boolean", false, "Clear existing text first")
            ),
            requiredPermissions = listOf("BIND_ACCESSIBILITY_SERVICE"),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.NON_IDEMPOTENT,
            verificationContract = "Verifies text entry separately from submit action."
        ),
        AndroidActionDescriptor(
            name = "scroll",
            category = "Screen",
            description = "Scroll the active screen in a direction.",
            parameters = listOf(
                AndroidActionParameter("direction", "string", true, "Direction", listOf("down", "up", "left", "right")),
                AndroidActionParameter("amount", "string", false, "Step or page", listOf("step", "page"))
            ),
            requiredPermissions = listOf("BIND_ACCESSIBILITY_SERVICE"),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Checks if screen content changed after scroll gesture."
        ),
        AndroidActionDescriptor(
            name = "press_key",
            category = "Screen",
            description = "Press a global navigation or IME key.",
            parameters = listOf(
                AndroidActionParameter("key", "string", true, "Key", listOf("back", "home", "recents", "notifications", "enter"))
            ),
            requiredPermissions = listOf("BIND_ACCESSIBILITY_SERVICE"),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Reports observed transition after key dispatch."
        ),
        AndroidActionDescriptor(
            name = "wait",
            category = "Screen",
            description = "Wait briefly for a loading screen to settle and inspect again.",
            parameters = listOf(
                AndroidActionParameter("ms", "integer", true, "Milliseconds (200..2500)")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.READ_ONLY_LOCAL,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.READ_ONLY,
            verificationContract = "Returns fresh screen snapshot after delay."
        ),
        AndroidActionDescriptor(
            name = "open_app",
            category = "Apps",
            description = "Launch an installed app by display name.",
            parameters = listOf(
                AndroidActionParameter("app_name", "string", true, "Display name of the app")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Checks foreground package read-back where Accessibility is active."
        ),
        AndroidActionDescriptor(
            name = "open_url",
            category = "Apps",
            description = "Open an HTTP or HTTPS URL in the browser or matching app.",
            parameters = listOf(
                AndroidActionParameter("url", "string", true, "HTTP or HTTPS URL")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.NON_IDEMPOTENT,
            verificationContract = "Reports VERIFICATION_REQUIRED because external page load has no callback."
        ),
        AndroidActionDescriptor(
            name = "play_media",
            category = "Media",
            description = "Search and request playback of a video or music track using official Android media/video intents.",
            parameters = listOf(
                AndroidActionParameter("query", "string", true, "Video or music title, artist, or topic"),
                AndroidActionParameter("media_type", "string", false, "Target media type", listOf("video", "music", "any"))
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Returns SUCCESS only when AudioManager.isMusicActive confirms playback; otherwise VERIFICATION_REQUIRED so the app never claims false playback."
        ),
        AndroidActionDescriptor(
            name = "media_control",
            category = "Media",
            description = "Control active media playback.",
            parameters = listOf(
                AndroidActionParameter("action", "string", true, "Media action", listOf("play", "pause", "play_pause", "next", "previous", "stop"))
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Reads back AudioManager.isMusicActive to distinguish confirmed state vs unverified dispatch."
        ),
        AndroidActionDescriptor(
            name = "open_settings",
            category = "Device",
            description = "Open a specific supported Android Settings screen or quick panel.",
            parameters = listOf(
                AndroidActionParameter(
                    "section",
                    "string",
                    true,
                    "Settings destination",
                    listOf("main", "wifi", "bluetooth", "sound", "display", "battery", "accessibility", "language", "date", "apps", "storage", "network")
                )
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Checks foreground transition to Settings when Accessibility is enabled."
        ),
        AndroidActionDescriptor(
            name = "set_volume",
            category = "Device",
            description = "Set or adjust media volume.",
            parameters = listOf(
                AndroidActionParameter("percent", "integer", false, "Target volume 0..100"),
                AndroidActionParameter("direction", "string", false, "up, down, mute, or unmute")
            ),
            requiredPermissions = listOf("MODIFY_AUDIO_SETTINGS"),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Reads back STREAM_MUSIC volume level after adjustment."
        ),
        AndroidActionDescriptor(
            name = "set_flashlight",
            category = "Device",
            description = "Turn the device flashlight on or off.",
            parameters = listOf(
                AndroidActionParameter("on", "boolean", true, "True for on, false for off")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Awaits CameraManager.TorchCallback confirmation."
        ),
        AndroidActionDescriptor(
            name = "set_alarm",
            category = "Clock",
            description = "Set an alarm using the clock app.",
            parameters = listOf(
                AndroidActionParameter("hour", "integer", true, "Hour 0..23"),
                AndroidActionParameter("minute", "integer", true, "Minute 0..59"),
                AndroidActionParameter("label", "string", false, "Optional label")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.NON_IDEMPOTENT,
            verificationContract = "Android does not expose a creation callback; returns VERIFICATION_REQUIRED."
        ),
        AndroidActionDescriptor(
            name = "set_timer",
            category = "Clock",
            description = "Start a countdown timer.",
            parameters = listOf(
                AndroidActionParameter("seconds", "integer", true, "Duration in seconds"),
                AndroidActionParameter("label", "string", false, "Optional label")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.NON_IDEMPOTENT,
            verificationContract = "Android does not expose a creation callback; returns VERIFICATION_REQUIRED."
        ),
        AndroidActionDescriptor(
            name = "prepare_message",
            category = "Communication",
            description = "Resolve contact and prepare a message draft in SMS or WhatsApp after explicit one-time confirmation; never silently sends.",
            parameters = listOf(
                AndroidActionParameter("recipient", "string", true, "Contact name or phone number"),
                AndroidActionParameter("body", "string", true, "Message text to prepare"),
                AndroidActionParameter("channel", "string", false, "Target messaging app", listOf("sms", "whatsapp"))
            ),
            requiredPermissions = listOf("READ_CONTACTS"),
            risk = AgentActionRisk.EXTERNAL_COMMUNICATION,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.NON_IDEMPOTENT,
            verificationContract = "Always requires trusted one-time user confirmation; opens composer draft with prefilled text and never sends silently."
        ),
        AndroidActionDescriptor(
            name = "call_contact",
            category = "Communication",
            description = "Place a phone call or open the dialer after explicit one-time confirmation.",
            parameters = listOf(
                AndroidActionParameter("name", "string", true, "Contact name or phone number")
            ),
            requiredPermissions = listOf("READ_CONTACTS", "CALL_PHONE"),
            risk = AgentActionRisk.EXTERNAL_COMMUNICATION,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.NON_IDEMPOTENT,
            verificationContract = "Always requires trusted one-time user confirmation; Android does not confirm call connection."
        ),
        AndroidActionDescriptor(
            name = "set_voice",
            category = "Assistant",
            description = "Switch the active assistant voice among the 8 built-in voices.",
            parameters = listOf(
                AndroidActionParameter("name", "string", true, "Built-in voice name")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Persists and verifies selected voice immediately."
        ),
        AndroidActionDescriptor(
            name = "lookup_contact",
            category = "Communication",
            description = "Look up matching contacts by name using Android Contacts so the assistant can disambiguate recipients before calling or messaging.",
            parameters = listOf(
                AndroidActionParameter("query", "string", true, "Contact name or partial phone number")
            ),
            requiredPermissions = listOf("READ_CONTACTS"),
            risk = AgentActionRisk.READ_ONLY_LOCAL,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.READ_ONLY,
            verificationContract = "Returns matched contact count and display names/numbers locally without guessing ambiguous matches."
        ),
        AndroidActionDescriptor(
            name = "search_web",
            category = "Search",
            description = "Search Google, YouTube, or Google Maps for a topic using official HTTPS search URLs.",
            parameters = listOf(
                AndroidActionParameter("query", "string", true, "Search topic or query"),
                AndroidActionParameter("engine", "string", false, "Search destination", listOf("google", "youtube", "maps"))
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Dispatches HTTPS search intent and reports VERIFICATION_REQUIRED with observed foreground package."
        ),
        AndroidActionDescriptor(
            name = "prepare_comment",
            category = "Communication",
            description = "Prepare and copy a comment draft after explicit in-app confirmation; never claims a comment was published without platform confirmation.",
            parameters = listOf(
                AndroidActionParameter("platform", "string", true, "Target app or platform (e.g., YouTube, Facebook, Instagram)"),
                AndroidActionParameter("text", "string", true, "Exact comment text to prepare")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.EXTERNAL_COMMUNICATION,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.NON_IDEMPOTENT,
            verificationContract = "Requires trusted one-time user confirmation showing the exact comment; copies to clipboard and reports draft-only status because external apps lack open comment-posting APIs."
        ),
        AndroidActionDescriptor(
            name = "browser_action",
            category = "Browser",
            description = "Control the integrated in-app AI Browser to open URLs, search the web, navigate history, manage tabs, scroll, find text, read visible page context, or toggle desktop mode. Prefer browser_action over kicking out to an external browser when the user wants to browse or look up info live inside Mirah AI.",
            parameters = listOf(
                AndroidActionParameter("action", "string", true, "Browser command to execute inside the active Mirah AI Browser tab", listOf("navigate", "search", "scroll_down", "scroll_up", "go_back", "go_forward", "reload", "stop", "new_tab", "close_tab", "switch_tab", "find_text", "read_summarize", "open_home", "toggle_desktop")),
                AndroidActionParameter("value", "string", false, "Optional URL, search query, text to find, question to summarize, or 1-based tab number")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.DEVICE_CHANGE,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.IDEMPOTENT_STATE,
            verificationContract = "Runs inside the hardened in-app AI Browser WebView and returns explicit status plus current URL/title/context notice."
        ),
        AndroidActionDescriptor(
            name = "open_recent_activity",
            category = "Navigation",
            description = "Open Mirah AI's in-app Recent Activity screen to inspect completed and failed operations.",
            parameters = emptyList(),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.READ_ONLY_LOCAL,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.READ_ONLY,
            verificationContract = "Navigates directly to the in-app Recent Activity screen."
        ),
        AndroidActionDescriptor(
            name = "task_done",
            category = "Control",
            description = "Close the multi-step task loop and reset step budget.",
            parameters = listOf(
                AndroidActionParameter("summary", "string", true, "Short plain-English summary")
            ),
            requiredPermissions = emptyList(),
            risk = AgentActionRisk.READ_ONLY_LOCAL,
            timeoutMs = DEFAULT_TIMEOUT_MS,
            idempotency = ActionIdempotencyClass.READ_ONLY,
            verificationContract = "Loop marker only; never proves completion by itself."
        )
    )

    private val byName: Map<String, AndroidActionDescriptor> = ACTIONS.associateBy { it.name }

    fun descriptorFor(toolName: String): AndroidActionDescriptor? = byName[toolName.trim()]

    fun allNames(): Set<String> = byName.keys
}

/**
 * Deterministic, pure-JVM intent classifier & structured action planner used to
 * validate and route high-value user requests across video, music, messaging,
 * settings, and device controls before execution.
 */
object AndroidActionPlanner {
    fun classifyAndPlan(rawUtterance: String): PlannedAction {
        val text = rawUtterance.trim()
        val lower = text.lowercase()
        if (lower.isEmpty()) {
            return PlannedAction(PlannedIntentType.CONVERSATION, null, emptyMap(), false, "Empty input.")
        }

        // 1. Settings destinations
        val settingsSection = detectSettingsSection(lower)
        if (settingsSection != null && (
                "setting" in lower || "সেটিং" in lower || "panel" in lower ||
                    "open wifi" in lower || "open bluetooth" in lower || "ওয়াইফাই" in lower ||
                    "ব্লুটুথ" in lower || "accessibility" in lower
                )
        ) {
            return PlannedAction(
                intent = PlannedIntentType.OPEN_SETTINGS,
                toolName = "open_settings",
                arguments = mapOf("section" to settingsSection),
                requiresExplicitConfirmation = false,
                executionNote = "Opens Android '$settingsSection' settings screen directly."
            )
        }

        // 2. Video playback (distinct from simply opening YouTube!)
        val videoMatch = Regex("""(?:play|watch|search)\s+(?:a\s+|the\s+)?video\s*(?:of|for|about)?\s*(.*)""", RegexOption.IGNORE_CASE).find(text)
        if (videoMatch != null || "ভিডিও চালাও" in lower || "ভিডিও দেখাও" in lower) {
            val query = videoMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
                .ifBlank { text.replace(Regex("(ভিডিও চালাও|ভিডিও দেখাও)"), "").trim() }
                .ifBlank { "trending" }
            return PlannedAction(
                intent = PlannedIntentType.PLAY_VIDEO,
                toolName = "play_media",
                arguments = mapOf("query" to query, "media_type" to "video"),
                requiresExplicitConfirmation = false,
                executionNote = "Opens video search/player intent and only confirms playback if AudioManager reports active audio."
            )
        }

        // 3. Music playback
        val musicMatch = Regex("""(?:play|open)\s+(?:my\s+)?(?:music|song|audio|track)\s*(?:called|of|for)?\s*(.*)""", RegexOption.IGNORE_CASE).find(text)
        if (musicMatch != null || "গান চালাও" in lower || "মিউজিক চালাও" in lower) {
            val query = musicMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
                .replace(Regex("""^(and\s+)?play(\s+it)?$""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "music" }
            return PlannedAction(
                intent = PlannedIntentType.PLAY_MUSIC,
                toolName = "play_media",
                arguments = mapOf("query" to query, "media_type" to "music"),
                requiresExplicitConfirmation = false,
                executionNote = "Dispatches official MEDIA_PLAY_FROM_SEARCH intent and verifies AudioManager.isMusicActive."
            )
        }

        // 4. Messaging draft (ALWAYS requires explicit one-time confirmation)
        val msgMatch = Regex("""(?:send|write|text)\s+(?:a\s+)?(?:whatsapp\s+)?(?:message|sms|text)\s+to\s+([A-Za-z0-9\s+@._-]+?)(?:\s+(?:saying|that|:)\s+(.+))?$""", RegexOption.IGNORE_CASE).find(text)
        if (msgMatch != null) {
            val channel = if ("whatsapp" in lower) "whatsapp" else "sms"
            val recipient = msgMatch.groupValues[1].trim()
            val body = msgMatch.groupValues.getOrNull(2)?.trim().orEmpty()
            return PlannedAction(
                intent = PlannedIntentType.PREPARE_MESSAGE,
                toolName = "prepare_message",
                arguments = buildMap {
                    put("recipient", recipient)
                    put("body", body)
                    put("channel", channel)
                },
                requiresExplicitConfirmation = true,
                executionNote = "Prepares a draft in $channel after explicit one-time confirmation; never silently sends."
            )
        }

        // 5. Phone call (ALWAYS requires explicit one-time confirmation)
        val callMatch = Regex("""^call\s+([A-Za-z0-9\s+@._-]+)$""", RegexOption.IGNORE_CASE).find(text)
        if (callMatch != null) {
            return PlannedAction(
                intent = PlannedIntentType.CALL_CONTACT,
                toolName = "call_contact",
                arguments = mapOf("name" to callMatch.groupValues[1].trim()),
                requiresExplicitConfirmation = true,
                executionNote = "Places call or opens dialer only after explicit one-time confirmation."
            )
        }

        // 6. Simple media controls
        when {
            lower in setOf("pause", "pause music", "pause video", "stop music") -> {
                return PlannedAction(PlannedIntentType.MEDIA_CONTROL, "media_control", mapOf("action" to "pause"), false, "Dispatches KEYCODE_MEDIA_PAUSE and verifies state.")
            }
            lower in setOf("resume", "next song", "skip track", "next track") -> {
                val action = if ("next" in lower || "skip" in lower) "next" else "play"
                return PlannedAction(PlannedIntentType.MEDIA_CONTROL, "media_control", mapOf("action" to action), false, "Dispatches media transport key.")
            }
        }

        // 7. Comment preparation (English + Bengali — ALWAYS requires explicit confirmation)
        val commentMatch = Regex("""(?:write|post|add|leave)\s+(?:a\s+)?comment(?:\s+on\s+([A-Za-z0-9\s]+?))?(?:\s+(?:saying|that|:)\s+(.+))?$""", RegexOption.IGNORE_CASE).find(text)
        if (commentMatch != null || "কমেন্ট" in lower || "মন্তব্য" in lower) {
            val platform = commentMatch?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { "current app" }
            val body = commentMatch?.groupValues?.getOrNull(2)?.trim().orEmpty()
            return PlannedAction(
                intent = PlannedIntentType.PREPARE_COMMENT,
                toolName = "prepare_comment",
                arguments = mapOf("platform" to platform, "text" to body),
                requiresExplicitConfirmation = true,
                executionNote = "Prepares the exact comment draft after confirmation; never claims it was posted without platform evidence."
            )
        }

        // 8. Recent activity navigation
        if ("recent activity" in lower || "সাম্প্রতিক কাজ" in lower || "অ্যাক্টিভিটি দেখাও" in lower) {
            return PlannedAction(
                intent = PlannedIntentType.OPEN_RECENT_ACTIVITY,
                toolName = "open_recent_activity",
                arguments = emptyMap(),
                requiresExplicitConfirmation = false,
                executionNote = "Opens Mirah AI Recent Activity screen directly."
            )
        }

        // 9. Flashlight (English + Bengali)
        if ("flashlight" in lower || "torch" in lower || "ফ্ল্যাশলাইট" in lower || "টর্চ" in lower) {
            val turnOn = !("off" in lower || "বন্ধ" in lower)
            return PlannedAction(
                intent = PlannedIntentType.SET_FLASHLIGHT,
                toolName = "set_flashlight",
                arguments = mapOf("on" to turnOn.toString()),
                requiresExplicitConfirmation = false,
                executionNote = "Toggles camera torch and awaits TorchCallback confirmation."
            )
        }

        // 10. Alarm (English + Bengali)
        if ("alarm" in lower || "অ্যালার্ম" in lower) {
            return PlannedAction(
                intent = PlannedIntentType.SET_ALARM,
                toolName = "set_alarm",
                arguments = emptyMap(),
                requiresExplicitConfirmation = false,
                executionNote = "Dispatches Android clock alarm intent with requested hour and minute."
            )
        }

        // 11. Web / YouTube search (English + Bengali)
        val searchMatch = Regex("""(?:search\s+(?:for|on\s+(youtube|google|maps))\s+(.+)|find\s+(.+)\s+on\s+(youtube|google|maps))""", RegexOption.IGNORE_CASE).find(text)
        if (searchMatch != null || "সার্চ করো" in lower || "খোঁজো" in lower) {
            val engine = when {
                "youtube" in lower || "ইউটিউব" in lower -> "youtube"
                "maps" in lower || "ম্যাপ" in lower -> "maps"
                else -> "google"
            }
            val rawQuery = (searchMatch?.groupValues?.getOrNull(2)?.ifBlank { null }
                ?: searchMatch?.groupValues?.getOrNull(3)?.ifBlank { null }
                ?: text)
            val query = rawQuery
                .replace(Regex("""(সার্চ করো|খোঁজো|search for|on youtube|on google|on maps)""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (query.isNotEmpty()) {
                return PlannedAction(
                    intent = PlannedIntentType.SEARCH_WEB,
                    toolName = "search_web",
                    arguments = mapOf("query" to query, "engine" to engine),
                    requiresExplicitConfirmation = false,
                    executionNote = "Opens verified HTTPS search on $engine."
                )
            }
        }

        // 12. Bengali messaging command fallback
        if ("মেসেজ" in lower || "বার্তা" in lower) {
            val channel = if ("whatsapp" in lower || "হোয়াটসঅ্যাপ" in lower || "হোয়াটসঅ্যাপ" in lower) "whatsapp" else "sms"
            return PlannedAction(
                intent = PlannedIntentType.PREPARE_MESSAGE,
                toolName = "prepare_message",
                arguments = mapOf("channel" to channel),
                requiresExplicitConfirmation = true,
                executionNote = "Prepares a draft in $channel after explicit confirmation; never sends silently."
            )
        }

        // 13. Contact lookup
        val contactMatch = Regex("""(?:find|lookup|look up|search)\s+contact\s+([A-Za-z0-9\s+@._-]+)""", RegexOption.IGNORE_CASE).find(text)
        if (contactMatch != null) {
            return PlannedAction(
                intent = PlannedIntentType.LOOKUP_CONTACT,
                toolName = "lookup_contact",
                arguments = mapOf("query" to contactMatch.groupValues[1].trim()),
                requiresExplicitConfirmation = false,
                executionNote = "Queries Android Contacts locally to resolve ambiguous names."
            )
        }

        return PlannedAction(PlannedIntentType.CONVERSATION, null, emptyMap(), false, "Handled as conversational or multi-step screen request.")
    }

    private fun detectSettingsSection(lower: String): String? = when {
        "wi-fi" in lower || "wifi" in lower || "ওয়াইফাই" in lower -> "wifi"
        "bluetooth" in lower || "ব্লুটুথ" in lower -> "bluetooth"
        "sound" in lower || "volume" in lower || "audio" in lower -> "sound"
        "display" in lower || "brightness" in lower -> "display"
        "battery" in lower -> "battery"
        "accessibility" in lower -> "accessibility"
        "language" in lower || "locale" in lower -> "language"
        "date" in lower || "time" in lower -> "date"
        "storage" in lower -> "storage"
        "network" in lower || "internet" in lower || "mobile data" in lower -> "network"
        "app" in lower -> "apps"
        "setting" in lower || "সেটিং" in lower -> "main"
        else -> null
    }
}
