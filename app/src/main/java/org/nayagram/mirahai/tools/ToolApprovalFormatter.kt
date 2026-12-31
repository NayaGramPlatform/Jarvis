package org.nayagram.mirahai.tools

/**
 * Generates clear, sanitized human-readable descriptions for the trusted
 * confirmation dialog. Never exposes raw text entered into type_text.
 */
object ToolApprovalFormatter {
    private const val MAX_FIELD_CHARS = 64

    fun describe(toolName: String, args: Map<String, String>): String {
        val raw = when (toolName.trim()) {
            "tap" -> {
                val label = clean(args["label"])
                val mode = clean(args["mode"]).ifBlank { "tap" }
                if (label.isNotEmpty()) "$mode \"$label\"" else "$mode element #${clean(args["number"])}"
            }
            "type_text" -> {
                val target = clean(args["label"]).ifBlank { "element #${clean(args["number"])}" }
                val len = args["text"].orEmpty().length
                "Type text ($len characters) into \"$target\""
            }
            "scroll" -> "Scroll ${clean(args["direction"]).ifBlank { "down" }}"
            "press_key" -> "Press system key: ${clean(args["key"])}"
            "open_app" -> "Open app: ${clean(args["app_name"])}"
            "open_url" -> "Open link: ${clean(args["url"])}"
            "play_media" -> {
                val mediaType = clean(args["media_type"]).ifBlank { "media" }
                "Search and play $mediaType: \"${clean(args["query"])}\""
            }
            "media_control" -> "Media control: ${clean(args["action"])}"
            "open_settings" -> "Open Android settings: ${clean(args["section"]).ifBlank { "main" }}"
            "set_volume" -> {
                val pct = clean(args["percent"])
                val dir = clean(args["direction"])
                if (pct.isNotEmpty()) "Set volume to $pct%" else "Adjust volume $dir"
            }
            "set_flashlight" -> {
                val on = args["on"]?.equals("true", ignoreCase = true) == true
                if (on) "Turn flashlight on" else "Turn flashlight off"
            }
            "set_alarm" -> "Set alarm for ${clean(args["hour"])}:${clean(args["minute"]).padStart(2, '0')}"
            "set_timer" -> "Set timer for ${clean(args["seconds"])} seconds"
            "prepare_message" -> {
                val channel = clean(args["channel"]).ifBlank { "sms" }.uppercase()
                val bodyLen = args["body"].orEmpty().length
                "Prepare $channel message draft to \"${clean(args["recipient"])}\" ($bodyLen characters)"
            }
            "lookup_contact" -> "Look up contact: ${clean(args["query"])}"
            "search_web" -> {
                val engine = clean(args["engine"]).ifBlank { "google" }
                "Search $engine for: \"${clean(args["query"])}\""
            }
            "prepare_comment" -> {
                val platform = clean(args["platform"]).ifBlank { "app" }
                val len = args["text"].orEmpty().length
                "Prepare comment draft for $platform ($len characters)"
            }
            "browser_action" -> {
                val act = clean(args["action"]).ifBlank { "navigate" }
                val value = clean(args["value"])
                if (value.isNotEmpty()) "Browser $act: \"$value\"" else "Browser action: $act"
            }
            "open_recent_activity" -> "Open Mirah AI Recent Activity"
            "call_contact" -> "Place phone call to: ${clean(args["name"])}"
            "set_voice" -> "Switch live voice to: ${clean(args["name"])}"
            else -> "Run action: ${clean(toolName)}"
        }
        return raw.replace(Regex("""\s+"""), " ")
            .filterNot { it.isISOControl() }
            .trim()
            .ifBlank { "Run requested device action" }
    }

    /**
     * Exact human-readable content preview shown strictly inside the trusted
     * confirmation dialog for messaging and comment drafts so users can verify
     * every character before approving. Never logged or sent back to the model.
     */
    fun exactContentPreview(toolName: String, args: Map<String, String>): String? =
        when (toolName.trim()) {
            "prepare_message" -> {
                val channel = clean(args["channel"]).ifBlank { "sms" }.uppercase()
                val recipient = clean(args["recipient"])
                val body = sanitizePreview(args["body"])
                if (body.isBlank()) null else "$channel to $recipient:\n\"$body\""
            }
            "prepare_comment" -> {
                val platform = clean(args["platform"]).ifBlank { "current app" }
                val body = sanitizePreview(args["text"])
                if (body.isBlank()) null else "Comment for $platform:\n\"$body\""
            }
            else -> null
        }

    private fun sanitizePreview(value: String?): String =
        value.orEmpty()
            .filterNot { it.isISOControl() && it != '\n' }
            .trim()
            .take(500)

    private fun clean(value: String?): String =
        value.orEmpty()
            .replace(Regex("""\s+"""), " ")
            .filterNot { it.isISOControl() }
            .trim()
            .take(MAX_FIELD_CHARS)
}
