package org.nayagram.mirahai.live

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import org.nayagram.mirahai.data.JarvisConstants

/**
 * Pure-Kotlin representation of a tool parameter and declaration so unit tests
 * can assert exact 1:1 parity with `ToolDeclarations.kt` even though
 * `FunctionDeclaration` fields are `internal` in `firebase-ai:18.3.0`.
 */
internal data class ParamSchemaSpec(
    val type: String,
    val description: String,
    val enumValues: List<String>? = null
) {
    fun toFirebaseSchema(): Schema = when (type) {
        "integer" -> Schema.integer(description)
        "boolean" -> Schema.boolean(description)
        "string" -> if (!enumValues.isNullOrEmpty()) {
            Schema.enumeration(values = enumValues, description = description)
        } else {
            Schema.string(description)
        }
        else -> error("Unsupported tool parameter schema type: $type")
    }
}

internal data class ToolSchemaSpec(
    val name: String,
    val description: String,
    val parameters: Map<String, ParamSchemaSpec> = emptyMap(),
    val required: List<String> = emptyList()
) {
    val optionalParameters: List<String>
        get() = parameters.keys.filterNot { it in required }

    fun toFunctionDeclaration(): FunctionDeclaration = FunctionDeclaration(
        name = name,
        description = description,
        parameters = parameters.mapValues { (_, spec) -> spec.toFirebaseSchema() },
        optionalParameters = optionalParameters
    )
}

/**
 * Builds Firebase AI Logic `Tool` declarations matching all 19 tools in
 * `ToolDeclarations.kt`.
 */
object FirebaseLiveToolSchemas {

    internal fun buildSpecs(): List<ToolSchemaSpec> = listOf(
        ToolSchemaSpec(
            name = "inspect_screen",
            description = "Inspect labeled interactive elements on the current screen."
        ),
        ToolSchemaSpec(
            name = "tap",
            description = "Tap or long-press an element from the latest inspect_screen list.",
            parameters = mapOf(
                "number" to ParamSchemaSpec("integer", "1-based element number from inspect_screen"),
                "label" to ParamSchemaSpec("string", "Exact element label from inspect_screen"),
                "mode" to ParamSchemaSpec("string", "tap or long_press", listOf("tap", "long_press"))
            ),
            required = listOf("number", "label")
        ),
        ToolSchemaSpec(
            name = "type_text",
            description = "Type text into an editable field from the latest inspect_screen list.",
            parameters = mapOf(
                "number" to ParamSchemaSpec("integer", "1-based element number"),
                "label" to ParamSchemaSpec("string", "Exact element label"),
                "text" to ParamSchemaSpec("string", "Text to type"),
                "submit" to ParamSchemaSpec("boolean", "Whether to submit/enter after typing"),
                "clear_first" to ParamSchemaSpec("boolean", "Whether to clear existing text first")
            ),
            required = listOf("number", "label", "text")
        ),
        ToolSchemaSpec(
            name = "scroll",
            description = "Scroll the current screen.",
            parameters = mapOf(
                "direction" to ParamSchemaSpec("string", "Scroll direction", listOf("down", "up", "left", "right")),
                "amount" to ParamSchemaSpec("string", "step or page", listOf("step", "page"))
            ),
            required = listOf("direction")
        ),
        ToolSchemaSpec(
            name = "press_key",
            description = "Press a global navigation or IME key.",
            parameters = mapOf(
                "key" to ParamSchemaSpec(
                    "string",
                    "Key name",
                    listOf("back", "home", "recents", "notifications", "enter")
                )
            ),
            required = listOf("key")
        ),
        ToolSchemaSpec(
            name = "wait",
            description = "Wait briefly for a loading screen to settle and inspect it again.",
            parameters = mapOf(
                "ms" to ParamSchemaSpec("integer", "Milliseconds to wait (200..2500)")
            ),
            required = listOf("ms")
        ),
        ToolSchemaSpec(
            name = "open_app",
            description = "Launch an installed app by name.",
            parameters = mapOf(
                "app_name" to ParamSchemaSpec("string", "Display name of the app")
            ),
            required = listOf("app_name")
        ),
        ToolSchemaSpec(
            name = "open_url",
            description = "Open a web URL directly in the browser or target app.",
            parameters = mapOf(
                "url" to ParamSchemaSpec("string", "HTTP or HTTPS URL")
            ),
            required = listOf("url")
        ),
        ToolSchemaSpec(
            name = "play_media",
            description = "Search and request playback of a video or music track using official Android media/video intents. Distinguishes app launch from confirmed playback.",
            parameters = mapOf(
                "query" to ParamSchemaSpec("string", "Video or music title, artist, or topic"),
                "media_type" to ParamSchemaSpec("string", "video, music, or any", listOf("video", "music", "any"))
            ),
            required = listOf("query")
        ),
        ToolSchemaSpec(
            name = "media_control",
            description = "Control active media playback.",
            parameters = mapOf(
                "action" to ParamSchemaSpec(
                    "string",
                    "Media action",
                    listOf("play", "pause", "play_pause", "next", "previous", "stop")
                )
            ),
            required = listOf("action")
        ),
        ToolSchemaSpec(
            name = "open_settings",
            description = "Open a specific supported Android Settings screen or quick panel.",
            parameters = mapOf(
                "section" to ParamSchemaSpec(
                    "string",
                    "Settings section to open",
                    listOf("main", "wifi", "bluetooth", "sound", "display", "battery", "accessibility", "language", "date", "apps", "storage", "network")
                )
            ),
            required = listOf("section")
        ),
        ToolSchemaSpec(
            name = "set_volume",
            description = "Set or adjust media volume.",
            parameters = mapOf(
                "percent" to ParamSchemaSpec("integer", "Target volume 0..100"),
                "direction" to ParamSchemaSpec("string", "up, down, mute, or unmute")
            )
        ),
        ToolSchemaSpec(
            name = "set_flashlight",
            description = "Turn the device flashlight on or off.",
            parameters = mapOf(
                "on" to ParamSchemaSpec("boolean", "True for on, false for off")
            ),
            required = listOf("on")
        ),
        ToolSchemaSpec(
            name = "set_alarm",
            description = "Set an alarm using the clock app.",
            parameters = mapOf(
                "hour" to ParamSchemaSpec("integer", "Hour 0..23"),
                "minute" to ParamSchemaSpec("integer", "Minute 0..59"),
                "label" to ParamSchemaSpec("string", "Optional alarm label")
            ),
            required = listOf("hour", "minute")
        ),
        ToolSchemaSpec(
            name = "set_timer",
            description = "Start a countdown timer.",
            parameters = mapOf(
                "seconds" to ParamSchemaSpec("integer", "Duration in seconds"),
                "label" to ParamSchemaSpec("string", "Optional timer label")
            ),
            required = listOf("seconds")
        ),
        ToolSchemaSpec(
            name = "prepare_message",
            description = "Resolve a contact and prepare a draft message in SMS or WhatsApp after explicit in-app confirmation. Never sends silently.",
            parameters = mapOf(
                "recipient" to ParamSchemaSpec("string", "Contact name or phone number"),
                "body" to ParamSchemaSpec("string", "Message text to prefill"),
                "channel" to ParamSchemaSpec("string", "sms or whatsapp", listOf("sms", "whatsapp"))
            ),
            required = listOf("recipient", "body")
        ),
        ToolSchemaSpec(
            name = "call_contact",
            description = "Temporarily unavailable: calling requires trusted in-app confirmation, which is not yet integrated.",
            parameters = mapOf(
                "name" to ParamSchemaSpec("string", "Contact name or phone number")
            ),
            required = listOf("name")
        ),
        ToolSchemaSpec(
            name = "set_voice",
            description = "Switch Mirah AI's voice to one of the 8 built-in voices.",
            parameters = mapOf(
                "name" to ParamSchemaSpec("string", "Voice name", JarvisConstants.ALL_VOICES)
            ),
            required = listOf("name")
        ),
        ToolSchemaSpec(
            name = "lookup_contact",
            description = "Look up matching contacts by name using Android Contacts so recipients are never guessed.",
            parameters = mapOf(
                "query" to ParamSchemaSpec("string", "Contact name or partial phone number")
            ),
            required = listOf("query")
        ),
        ToolSchemaSpec(
            name = "search_web",
            description = "Search Google, YouTube, or Google Maps using official HTTPS search URLs.",
            parameters = mapOf(
                "query" to ParamSchemaSpec("string", "Search topic or query"),
                "engine" to ParamSchemaSpec("string", "Search destination", listOf("google", "youtube", "maps"))
            ),
            required = listOf("query")
        ),
        ToolSchemaSpec(
            name = "prepare_comment",
            description = "Prepare and copy a comment draft after explicit in-app confirmation. Never claims a comment was posted without platform confirmation.",
            parameters = mapOf(
                "platform" to ParamSchemaSpec("string", "Target app or platform (e.g., YouTube, Facebook, Instagram)"),
                "text" to ParamSchemaSpec("string", "Exact comment text to prepare")
            ),
            required = listOf("platform", "text")
        ),
        ToolSchemaSpec(
            name = "browser_action",
            description = "Control the integrated in-app AI Browser to open URLs, search the web, navigate history, manage tabs, scroll, find text, read visible page context, or toggle desktop mode. Prefer browser_action over kicking out to an external browser when the user wants to browse or look up info live inside Mirah AI.",
            parameters = mapOf(
                "action" to ParamSchemaSpec("string", "Browser command to execute inside the active Mirah AI Browser tab", listOf("navigate", "search", "scroll_down", "scroll_up", "go_back", "go_forward", "reload", "stop", "new_tab", "close_tab", "switch_tab", "find_text", "read_summarize", "open_home", "toggle_desktop")),
                "value" to ParamSchemaSpec("string", "Optional URL, search query, text to find, question to summarize, or 1-based tab number")
            ),
            required = listOf("action")
        ),
        ToolSchemaSpec(
            name = "open_recent_activity",
            description = "Open Mirah AI's in-app Recent Activity screen to inspect recent operations.",
            parameters = emptyMap(),
            required = emptyList()
        ),
        ToolSchemaSpec(
            name = "task_done",
            description = "Close the multi-step task loop and reset its step budget; this tool does not verify that the requested outcome occurred.",
            parameters = mapOf(
                "summary" to ParamSchemaSpec("string", "Short plain-English summary")
            ),
            required = listOf("summary")
        )
    )

    fun buildDeclarations(): List<FunctionDeclaration> = buildSpecs().map { it.toFunctionDeclaration() }

    fun buildTools(): List<Tool> = listOf(Tool.functionDeclarations(buildDeclarations()))
}
