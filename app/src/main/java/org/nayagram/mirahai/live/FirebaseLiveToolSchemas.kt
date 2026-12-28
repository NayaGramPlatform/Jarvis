package org.nayagram.mirahai.live

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import org.nayagram.mirahai.data.JarvisConstants

/**
 * Builds Firebase AI Logic `Tool` declarations matching all 16 tools in
 * `ToolDeclarations.kt`. Unit tests assert exact 1:1 parity for names,
 * descriptions, parameter keys, types, enums, and required/optional sets.
 */
object FirebaseLiveToolSchemas {

    fun buildDeclarations(): List<FunctionDeclaration> = listOf(
        FunctionDeclaration(
            name = "inspect_screen",
            description = "Inspect labeled interactive elements on the current screen.",
            parameters = emptyMap(),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "tap",
            description = "Tap or long-press an element from the latest inspect_screen list.",
            parameters = mapOf(
                "number" to Schema.integer("1-based element number from inspect_screen"),
                "label" to Schema.string("Exact element label from inspect_screen"),
                "mode" to Schema.enumeration(
                    values = listOf("tap", "long_press"),
                    description = "tap or long_press"
                )
            ),
            optionalParameters = listOf("mode")
        ),
        FunctionDeclaration(
            name = "type_text",
            description = "Type text into an editable field from the latest inspect_screen list.",
            parameters = mapOf(
                "number" to Schema.integer("1-based element number"),
                "label" to Schema.string("Exact element label"),
                "text" to Schema.string("Text to type"),
                "submit" to Schema.boolean("Whether to submit/enter after typing"),
                "clear_first" to Schema.boolean("Whether to clear existing text first")
            ),
            optionalParameters = listOf("submit", "clear_first")
        ),
        FunctionDeclaration(
            name = "scroll",
            description = "Scroll the current screen.",
            parameters = mapOf(
                "direction" to Schema.enumeration(
                    values = listOf("down", "up", "left", "right"),
                    description = "Scroll direction"
                ),
                "amount" to Schema.enumeration(
                    values = listOf("step", "page"),
                    description = "step or page"
                )
            ),
            optionalParameters = listOf("amount")
        ),
        FunctionDeclaration(
            name = "press_key",
            description = "Press a global navigation or IME key.",
            parameters = mapOf(
                "key" to Schema.enumeration(
                    values = listOf("back", "home", "recents", "notifications", "enter"),
                    description = "Key name"
                )
            ),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "wait",
            description = "Wait briefly for a loading screen to settle and inspect it again.",
            parameters = mapOf(
                "ms" to Schema.integer("Milliseconds to wait (200..2500)")
            ),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "open_app",
            description = "Launch an installed app by name.",
            parameters = mapOf(
                "app_name" to Schema.string("Display name of the app")
            ),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "open_url",
            description = "Open a web URL directly in the browser or target app.",
            parameters = mapOf(
                "url" to Schema.string("HTTP or HTTPS URL")
            ),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "media_control",
            description = "Control active media playback.",
            parameters = mapOf(
                "action" to Schema.enumeration(
                    values = listOf("play", "pause", "play_pause", "next", "previous", "stop"),
                    description = "Media action"
                )
            ),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "set_volume",
            description = "Set or adjust media volume.",
            parameters = mapOf(
                "percent" to Schema.integer("Target volume 0..100"),
                "direction" to Schema.string("up, down, mute, or unmute")
            ),
            optionalParameters = listOf("percent", "direction")
        ),
        FunctionDeclaration(
            name = "set_flashlight",
            description = "Turn the device flashlight on or off.",
            parameters = mapOf(
                "on" to Schema.boolean("True for on, false for off")
            ),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "set_alarm",
            description = "Set an alarm using the clock app.",
            parameters = mapOf(
                "hour" to Schema.integer("Hour 0..23"),
                "minute" to Schema.integer("Minute 0..59"),
                "label" to Schema.string("Optional alarm label")
            ),
            optionalParameters = listOf("label")
        ),
        FunctionDeclaration(
            name = "set_timer",
            description = "Start a countdown timer.",
            parameters = mapOf(
                "seconds" to Schema.integer("Duration in seconds"),
                "label" to Schema.string("Optional timer label")
            ),
            optionalParameters = listOf("label")
        ),
        FunctionDeclaration(
            name = "call_contact",
            description = "Temporarily unavailable: calling requires trusted in-app confirmation, which is not yet integrated.",
            parameters = mapOf(
                "name" to Schema.string("Contact name or phone number")
            ),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "set_voice",
            description = "Switch Jarvis's voice to one of the 8 built-in voices.",
            parameters = mapOf(
                "name" to Schema.enumeration(
                    values = JarvisConstants.ALL_VOICES,
                    description = "Voice name"
                )
            ),
            optionalParameters = emptyList()
        ),
        FunctionDeclaration(
            name = "task_done",
            description = "Mark the multi-step phone task complete and reset the step budget.",
            parameters = mapOf(
                "summary" to Schema.string("Short plain-English summary")
            ),
            optionalParameters = emptyList()
        )
    )

    fun buildTools(): List<Tool> = listOf(Tool.functionDeclarations(buildDeclarations()))
}
