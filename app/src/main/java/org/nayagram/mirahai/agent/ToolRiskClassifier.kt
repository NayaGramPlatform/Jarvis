package org.nayagram.mirahai.agent

/**
 * Conservative classification for the Android tools exposed to the live model.
 *
 * Unknown tool names deliberately have no classification; callers must treat
 * them as requiring confirmation (or reject them) rather than assume safety.
 */
object ToolRiskClassifier {

    fun riskFor(toolName: String): AgentActionRisk? = when (toolName) {
        "inspect_screen", "wait", "lookup_contact", "open_recent_activity", "task_done" -> AgentActionRisk.READ_ONLY_LOCAL

        "tap", "type_text", "scroll", "press_key",
        "open_app", "open_url", "search_web", "play_media", "media_control", "open_settings", "set_volume",
        "set_flashlight", "set_alarm", "set_timer", "set_voice" ->
            AgentActionRisk.DEVICE_CHANGE

        "call_contact", "prepare_message", "prepare_comment" -> AgentActionRisk.EXTERNAL_COMMUNICATION

        else -> null
    }

    fun requiresTrustedApproval(toolName: String): Boolean {
        val risk = riskFor(toolName) ?: return true
        return AgentAuthorizationPolicy.requiresUserConfirmation(risk)
    }

    /**
     * Evaluates whether a tool call requires an interactive confirmation dialog.
     *
     * When [confirmRoutineActions] is false (Smart Mode), routine user-requested
     * actions execute directly without repetitive pop-ups, while external calls
     * (call_contact), risky UI labels (Pay/Send/Delete/etc.), and unknown tools
     * still require explicit confirmation.
     */
    fun requiresTrustedApproval(
        toolName: String,
        arguments: Map<String, String>,
        confirmRoutineActions: Boolean,
        allowVoiceSendTaps: Boolean = false
    ): Boolean {
        val risk = riskFor(toolName) ?: return true
        if (confirmRoutineActions) {
            return AgentAuthorizationPolicy.requiresUserConfirmation(risk)
        }
        return when (risk) {
            AgentActionRisk.READ_ONLY_LOCAL -> false
            AgentActionRisk.EXTERNAL_COMMUNICATION -> {
                // Draft-only helpers (prepare_message opens composer draft; prepare_comment
                // copies draft to clipboard) never send/publish silently, so in Smart Hands-Free
                // Mode they run without an extra popup while call_contact stays protected.
                toolName != "prepare_message" && toolName != "prepare_comment"
            }
            AgentActionRisk.DATA_DISCLOSURE,
            AgentActionRisk.FINANCIAL_OR_ACCOUNT_ACTION -> true
            AgentActionRisk.DEVICE_CHANGE -> {
                if (toolName == "tap") {
                    org.nayagram.mirahai.tools.BlockedApps.isRiskyTapLabel(
                        label = arguments["label"].orEmpty(),
                        includeSendLabels = !allowVoiceSendTaps
                    )
                } else {
                    false
                }
            }
        }
    }
}
