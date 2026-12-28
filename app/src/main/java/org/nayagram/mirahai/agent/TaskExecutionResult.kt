package org.nayagram.mirahai.agent

import com.google.gson.JsonObject

/**
 * Structured outcome state for every tool execution in Mirah AI.
 *
 * A tool call being accepted or dispatched by Android is never by itself
 * sufficient evidence for [SUCCESS]. Callers must report uncertainty honestly
 * via [VERIFICATION_REQUIRED] or [PARTIAL_SUCCESS] and avoid blindly retrying
 * consequential operations.
 */
enum class TaskExecutionStatus {
    /** Observed post-action state or read-back verified the expected outcome. */
    SUCCESS,

    /** The primary action ran, but a secondary step or exact target was not achieved. */
    PARTIAL_SUCCESS,

    /** The action definitely did not run or verification proved it had no effect. */
    FAILED,

    /** Stopped by a safety, policy, approval, cancellation, budget, or dedup guard. */
    BLOCKED,

    /** Missing/ambiguous input or a human-only gate (login, CAPTCHA, OTP, permissions). */
    NEEDS_USER_INPUT,

    /** Action was dispatched (or may have executed), but final state could not be proven. */
    VERIFICATION_REQUIRED,
}

/**
 * Controls how recovery and duplicate-action prevention treat each tool.
 */
enum class ActionIdempotencyClass {
    /** Safe local observation; never deduplicated. */
    READ_ONLY,

    /** Converges toward a requested state and can be checked by read-back. */
    IDEMPOTENT_STATE,

    /** May duplicate real-world/UI effects if retried blindly after dispatch. */
    NON_IDEMPOTENT,
}

/**
 * Pure, Android-independent execution result that bridges cleanly to the
 * existing Gson `JsonObject` contract used by Gemini Live and Firebase Live.
 */
data class VerifiedActionResult(
    val status: TaskExecutionStatus,
    val tool: String,
    val actionDispatched: Boolean,
    val verified: Boolean = status == TaskExecutionStatus.SUCCESS,
    val stateChanged: Boolean? = null,
    val verificationNote: String,
    val errorCode: String? = null,
    val hint: String? = null,
    val retryAllowed: Boolean = false,
    val extras: Map<String, String> = emptyMap(),
) {
    /**
     * Backward-compatible JSON representation for both legacy WebSocket Live
     * and Firebase AI Logic Live tool response payloads.
     *
     * Only [TaskExecutionStatus.SUCCESS] sets `ok=true` so downstream prompts
     * and callers cannot mistake partial or unverified dispatches for success.
     */
    fun toToolJson(): JsonObject = JsonObject().apply {
        addProperty("ok", status == TaskExecutionStatus.SUCCESS)
        addProperty("status", status.name)
        addProperty("verified", verified)
        addProperty("action_dispatched", actionDispatched)
        addProperty("retry_allowed", retryAllowed)
        stateChanged?.let { addProperty("screen_changed", it) }
        addProperty("message", verificationNote)
        errorCode?.let { addProperty("error", it) }
        hint?.let { addProperty("hint", it) }
        for ((k, v) in extras) {
            addProperty(k, v)
        }
    }
}
