package org.nayagram.mirahai.tools

import org.nayagram.mirahai.agent.ToolRiskClassifier

/**
 * Pure, fail-closed authorization check shared by ToolDispatcher and JVM tests.
 * Never inspects or trusts model-supplied consent/approval arguments.
 */
object ToolDispatchGuard {
    sealed interface Decision {
        data object Allowed : Decision
        data class Denied(val error: String, val hint: String) : Decision
    }

    fun evaluate(
        toolName: String,
        arguments: Map<String, String>,
        cancelled: Boolean,
        trustedApprovalVerifier: ((toolName: String, args: Map<String, String>) -> Boolean)? = null,
        confirmRoutineActions: Boolean = true,
        allowVoiceSendTaps: Boolean = false
    ): Decision {
        if (cancelled) {
            return Decision.Denied("cancelled", "Stopped by user.")
        }
        val normalizedTool = toolName.trim()
        if (normalizedTool.isEmpty() || ToolRiskClassifier.riskFor(normalizedTool) == null) {
            return Decision.Denied("unknown_tool", "This tool is not registered.")
        }
        if (ToolRiskClassifier.requiresTrustedApproval(normalizedTool, arguments, confirmRoutineActions, allowVoiceSendTaps)) {
            // A broken UI/gate callback must never turn into permission to execute.
            // Treat both a missing verifier and any verifier exception as denial.
            val approved = runCatching {
                trustedApprovalVerifier?.invoke(normalizedTool, arguments) == true
            }.getOrDefault(false)
            if (!approved) {
                return Decision.Denied(
                    "approval_required",
                    "This action requires your explicit approval in the Mirah AI confirmation dialog."
                )
            }
        }
        return Decision.Allowed
    }
}
