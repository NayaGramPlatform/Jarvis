package org.nayagram.mirahai.agent

/**
 * Conservative classification for the Android tools exposed to the live model.
 *
 * Unknown tool names deliberately have no classification; callers must treat
 * them as requiring confirmation (or reject them) rather than assume safety.
 */
object ToolRiskClassifier {

    fun riskFor(toolName: String): AgentActionRisk? = when (toolName) {
        "inspect_screen", "wait", "task_done" -> AgentActionRisk.READ_ONLY_LOCAL

        "tap", "type_text", "scroll", "press_key",
        "open_app", "open_url", "media_control", "set_volume",
        "set_flashlight", "set_alarm", "set_timer", "set_voice" ->
            AgentActionRisk.DEVICE_CHANGE

        "call_contact" -> AgentActionRisk.EXTERNAL_COMMUNICATION

        else -> null
    }

    fun requiresTrustedApproval(toolName: String): Boolean {
        val risk = riskFor(toolName) ?: return true
        return AgentAuthorizationPolicy.requiresUserConfirmation(risk)
    }
}
