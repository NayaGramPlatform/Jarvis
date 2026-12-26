package com.jarvis.assistant.agent

/**
 * Minimal, Android-independent contract for Jarvis agent tools.
 *
 * The model may suggest a tool call, but only this registry decides whether
 * the tool is known, its arguments are valid, and user confirmation is present.
 */
data class AgentToolCall(
    val toolId: String,
    val arguments: Map<String, String>,
)

data class AgentToolSpec(
    val id: String,
    val description: String,
    val requiresUserConfirmation: Boolean = true,
)

sealed interface AgentToolResult {
    data class Success(val message: String) : AgentToolResult
    data class Rejected(val reason: String) : AgentToolResult
    data class Failure(val message: String) : AgentToolResult
}

interface JarvisAgentTool {
    val spec: AgentToolSpec

    /** Return a human-readable validation error, or null when valid. */
    fun validate(arguments: Map<String, String>): String?

    /** Called only after validation and any required user confirmation. */
    suspend fun execute(arguments: Map<String, String>): AgentToolResult
}

fun interface UserConfirmation {
    suspend fun isConfirmed(call: AgentToolCall, description: String): Boolean
}

/**
 * Executes only explicitly registered tools. Unknown tools, invalid arguments,
 * and unconfirmed actions are rejected before tool code can run.
 */
class AgentToolRegistry(
    tools: List<JarvisAgentTool>,
    private val confirmation: UserConfirmation,
) {
    private val toolsById: Map<String, JarvisAgentTool>

    init {
        require(tools.map { it.spec.id }.distinct().size == tools.size) {
            "Agent tool IDs must be unique"
        }
        require(tools.all { it.spec.id.isNotBlank() }) {
            "Agent tool IDs must not be blank"
        }
        toolsById = tools.associateBy { it.spec.id }
    }

    fun availableTools(): List<AgentToolSpec> =
        toolsById.values.map { it.spec }

    suspend fun execute(call: AgentToolCall): AgentToolResult {
        val tool = toolsById[call.toolId]
            ?: return AgentToolResult.Rejected("This action is not available.")

        // Snapshot caller-owned arguments once so validation, confirmation,
        // and execution all operate on the same values across suspension.
        val arguments = call.arguments.toMap()
        val safeCall = call.copy(arguments = arguments)

        return try {
            val validationError = tool.validate(arguments)
            if (validationError != null) {
                return AgentToolResult.Rejected(validationError)
            }

            if (tool.spec.requiresUserConfirmation &&
                !confirmation.isConfirmed(safeCall, tool.spec.description)
            ) {
                return AgentToolResult.Rejected("Action cancelled by the user.")
            }

            tool.execute(arguments)
        } catch (cancelled: java.util.concurrent.CancellationException) {
            // Preserve structured concurrency: callers must observe cancellation.
            throw cancelled
        } catch (_: Exception) {
            // Validation, confirmation, and execution failures all fail closed.
            // Do not expose provider, platform, or implementation exception details.
            AgentToolResult.Failure("The action could not be completed.")
        }
    }
}
