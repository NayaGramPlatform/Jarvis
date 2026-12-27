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

/**
 * Set [requiresUserConfirmation] to false only for strictly read-only,
 * local, non-consequential operations. Any operation that changes device or
 * user data, contacts another person, shares information, or affects an
 * external service must keep confirmation enabled.
 */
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
    private data class RegisteredTool(
        val tool: JarvisAgentTool,
        val spec: AgentToolSpec,
    )

    private val toolsById: Map<String, RegisteredTool>

    init {
        // Read each spec once. A tool cannot change its ID or confirmation
        // policy later through a custom/dynamic spec getter.
        val registered = tools.map { tool ->
            RegisteredTool(tool = tool, spec = tool.spec)
        }
        val ids = registered.map { it.spec.id }
        require(ids.distinct().size == registered.size) {
            "Agent tool IDs must be unique"
        }
        require(registered.all { it.spec.id.isNotBlank() && it.spec.id == it.spec.id.trim() }) {
            "Agent tool IDs must be non-blank and must not contain surrounding whitespace"
        }
        require(registered.all { it.spec.description.isNotBlank() }) {
            "Agent tool descriptions must not be blank"
        }
        toolsById = registered.associateBy { it.spec.id }
    }

    fun availableTools(): List<AgentToolSpec> =
        toolsById.values.map { it.spec }

    suspend fun execute(call: AgentToolCall): AgentToolResult {
        val registered = toolsById[call.toolId]
            ?: return AgentToolResult.Rejected("This action is not available.")
        val tool = registered.tool
        val spec = registered.spec

        // Copy caller-owned values and wrap the snapshot as unmodifiable.
        // A Kotlin read-only Map alone can still be backed by a mutable JVM map.
        // This prevents caller/validator/confirmation code from changing the
        // values that later authorization and execution observe.
        val arguments = java.util.Collections.unmodifiableMap(
            java.util.LinkedHashMap(call.arguments)
        )
        val safeCall = call.copy(arguments = arguments)

        return try {
            val validationError = tool.validate(arguments)
            if (validationError != null) {
                return AgentToolResult.Rejected(validationError)
            }

            if (spec.requiresUserConfirmation &&
                !confirmation.isConfirmed(safeCall, spec.description)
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
