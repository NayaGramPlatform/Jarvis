package org.nayagram.mirahai.live

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/**
 * Builds Gemini Live functionDeclarations for all 23 screen and direct phone-control tools.
 */
object ToolDeclarations {

    fun buildFunctionDeclarations(): JsonArray {
        return JsonArray().apply {
            add(decl("inspect_screen", "Inspect labeled interactive elements on the current screen."))

            add(
                decl(
                    "tap",
                    "Tap or long-press an element from the latest inspect_screen list.",
                    props = mapOf(
                        "number" to prop("integer", "1-based element number from inspect_screen"),
                        "label" to prop("string", "Exact element label from inspect_screen"),
                        "mode" to prop("string", "tap or long_press", listOf("tap", "long_press"))
                    ),
                    required = listOf("number", "label")
                )
            )

            add(
                decl(
                    "type_text",
                    "Type text into an editable field from the latest inspect_screen list.",
                    props = mapOf(
                        "number" to prop("integer", "1-based element number"),
                        "label" to prop("string", "Exact element label"),
                        "text" to prop("string", "Text to type"),
                        "submit" to prop("boolean", "Whether to submit/enter after typing"),
                        "clear_first" to prop("boolean", "Whether to clear existing text first")
                    ),
                    required = listOf("number", "label", "text")
                )
            )

            add(
                decl(
                    "scroll",
                    "Scroll the current screen.",
                    props = mapOf(
                        "direction" to prop("string", "Scroll direction", listOf("down", "up", "left", "right")),
                        "amount" to prop("string", "step or page", listOf("step", "page"))
                    ),
                    required = listOf("direction")
                )
            )

            add(
                decl(
                    "press_key",
                    "Press a global navigation or IME key.",
                    props = mapOf(
                        "key" to prop("string", "Key name", listOf("back", "home", "recents", "notifications", "enter"))
                    ),
                    required = listOf("key")
                )
            )

            add(
                decl(
                    "wait",
                    "Wait briefly for a loading screen to settle and inspect it again.",
                    props = mapOf(
                        "ms" to prop("integer", "Milliseconds to wait (200..2500)")
                    ),
                    required = listOf("ms")
                )
            )

            add(
                decl(
                    "open_app",
                    "Launch an installed app by name.",
                    props = mapOf("app_name" to prop("string", "Display name of the app")),
                    required = listOf("app_name")
                )
            )

            add(
                decl(
                    "open_url",
                    "Open a web URL directly in the browser or target app.",
                    props = mapOf("url" to prop("string", "HTTP or HTTPS URL")),
                    required = listOf("url")
                )
            )

            add(
                decl(
                    "play_media",
                    "Search and request playback of a video or music track using official Android media/video intents. Distinguishes app launch from confirmed playback.",
                    props = mapOf(
                        "query" to prop("string", "Video or music title, artist, or topic"),
                        "media_type" to prop("string", "video, music, or any", listOf("video", "music", "any"))
                    ),
                    required = listOf("query")
                )
            )
            add(
                decl(
                    "media_control",
                    "Control active media playback.",
                    props = mapOf(
                        "action" to prop(
                            "string",
                            "Media action",
                            listOf("play", "pause", "play_pause", "next", "previous", "stop")
                        )
                    ),
                    required = listOf("action")
                )
            )

            add(
                decl(
                    "open_settings",
                    "Open a specific supported Android Settings screen or quick panel.",
                    props = mapOf(
                        "section" to prop(
                            "string",
                            "Settings section to open",
                            listOf("main", "wifi", "bluetooth", "sound", "display", "battery", "accessibility", "language", "date", "apps", "storage", "network")
                        )
                    ),
                    required = listOf("section")
                )
            )
            add(
                decl(
                    "set_volume",
                    "Set or adjust media volume.",
                    props = mapOf(
                        "percent" to prop("integer", "Target volume 0..100"),
                        "direction" to prop("string", "up, down, mute, or unmute")
                    )
                )
            )

            add(
                decl(
                    "set_flashlight",
                    "Turn the device flashlight on or off.",
                    props = mapOf("on" to prop("boolean", "True for on, false for off")),
                    required = listOf("on")
                )
            )

            add(
                decl(
                    "set_alarm",
                    "Set an alarm using the clock app.",
                    props = mapOf(
                        "hour" to prop("integer", "Hour 0..23"),
                        "minute" to prop("integer", "Minute 0..59"),
                        "label" to prop("string", "Optional alarm label")
                    ),
                    required = listOf("hour", "minute")
                )
            )

            add(
                decl(
                    "set_timer",
                    "Start a countdown timer.",
                    props = mapOf(
                        "seconds" to prop("integer", "Duration in seconds"),
                        "label" to prop("string", "Optional timer label")
                    ),
                    required = listOf("seconds")
                )
            )

            add(
                decl(
                    "prepare_message",
                    "Resolve a contact and prepare a draft message in SMS or WhatsApp after explicit in-app confirmation. Never sends silently.",
                    props = mapOf(
                        "recipient" to prop("string", "Contact name or phone number"),
                        "body" to prop("string", "Message text to prefill"),
                        "channel" to prop("string", "sms or whatsapp", listOf("sms", "whatsapp"))
                    ),
                    required = listOf("recipient", "body")
                )
            )
            add(
                decl(
                    "call_contact",
                    "Temporarily unavailable: calling requires trusted in-app confirmation, which is not yet integrated.",
                    props = mapOf(
                        "name" to prop("string", "Contact name or phone number")
                    ),
                    required = listOf("name")
                )
            )

            add(
                decl(
                    "set_voice",
                    "Switch Mirah AI's voice to one of the 8 built-in voices.",
                    props = mapOf(
                        "name" to prop(
                            "string",
                            "Voice name",
                            listOf("Aoede", "Charon", "Kore", "Fenrir", "Puck", "Leda", "Orus", "Zephyr")
                        )
                    ),
                    required = listOf("name")
                )
            )

            add(
                decl(
                    "lookup_contact",
                    "Look up matching contacts by name using Android Contacts so recipients are never guessed.",
                    props = mapOf(
                        "query" to prop("string", "Contact name or partial phone number")
                    ),
                    required = listOf("query")
                )
            )
            add(
                decl(
                    "search_web",
                    "Search Google, YouTube, or Google Maps using official HTTPS search URLs.",
                    props = mapOf(
                        "query" to prop("string", "Search topic or query"),
                        "engine" to prop("string", "Search destination", listOf("google", "youtube", "maps"))
                    ),
                    required = listOf("query")
                )
            )
            add(
                decl(
                    "prepare_comment",
                    "Prepare and copy a comment draft after explicit in-app confirmation. Never claims a comment was posted without platform confirmation.",
                    props = mapOf(
                        "platform" to prop("string", "Target app or platform (e.g., YouTube, Facebook, Instagram)"),
                        "text" to prop("string", "Exact comment text to prepare")
                    ),
                    required = listOf("platform", "text")
                )
            )
            add(
                decl(
                    "browser_action",
                    "Control the integrated in-app AI Browser to open URLs, search the web, navigate history, manage tabs, scroll, find text, read visible page context, or toggle desktop mode. Prefer browser_action over kicking out to an external browser when the user wants to browse or look up info live inside Mirah AI.",
                    props = mapOf(
                        "action" to prop("string", "Browser command to execute inside the active Mirah AI Browser tab", listOf("navigate", "search", "scroll_down", "scroll_up", "go_back", "go_forward", "reload", "stop", "new_tab", "close_tab", "switch_tab", "find_text", "read_summarize", "open_home", "toggle_desktop")),
                        "value" to prop("string", "Optional URL, search query, text to find, question to summarize, or 1-based tab number")
                    ),
                    required = listOf("action")
                )
            )
            add(
                decl(
                    "open_recent_activity",
                    "Open Mirah AI's in-app Recent Activity screen to inspect recent operations.",
                    props = emptyMap(),
                    required = emptyList()
                )
            )
            add(
                decl(
                    "task_done",
                    "Close the multi-step task loop and reset its step budget; this tool does not verify that the requested outcome occurred.",
                    props = mapOf("summary" to prop("string", "Short plain-English summary")),
                    required = listOf("summary")
                )
            )
        }
    }

    private fun decl(
        name: String,
        description: String,
        props: Map<String, JsonObject> = emptyMap(),
        required: List<String> = emptyList()
    ): JsonObject {
        return JsonObject().apply {
            addProperty("name", name)
            addProperty("description", description)
            if (props.isNotEmpty()) {
                val params = JsonObject().apply {
                    addProperty("type", "object")
                    val propObj = JsonObject()
                    for ((k, v) in props) propObj.add(k, v)
                    add("properties", propObj)
                    if (required.isNotEmpty()) {
                        val reqArr = JsonArray()
                        required.forEach { reqArr.add(it) }
                        add("required", reqArr)
                    }
                }
                add("parameters", params)
            }
        }
    }

    private fun prop(
        type: String,
        description: String,
        enumValues: List<String>? = null
    ): JsonObject {
        return JsonObject().apply {
            addProperty("type", type)
            addProperty("description", description)
            if (!enumValues.isNullOrEmpty()) {
                val arr = JsonArray()
                enumValues.forEach { arr.add(it) }
                add("enum", arr)
            }
        }
    }
}
