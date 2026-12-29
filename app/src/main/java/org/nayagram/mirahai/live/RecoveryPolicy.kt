package org.nayagram.mirahai.live

/**
 * Pure JVM state & recovery policy for intelligent error detection and bounded
 * retries. Never loops indefinitely and never retries destructive/irreversible actions.
 */
enum class RecoveryKind {
    TRANSIENT_NETWORK,
    AUTH_OR_KEY_ERROR,
    PERMISSION_REQUIRED,
    QUOTA_EXCEEDED,
    UNAVAILABLE_SERVICE,
    UNKNOWN_ERROR
}

data class RecoveryDecision(
    val kind: RecoveryKind,
    val shouldRetry: Boolean,
    val delayMs: Long,
    val attemptNumber: Int,
    val maxAttempts: Int,
    val userMessage: String
)

object RecoveryPolicy {
    const val MAX_TRANSIENT_RETRIES = 3
    private val BACKOFF_MS = longArrayOf(600L, 1_400L, 2_800L)

    fun classify(rawError: String?): RecoveryKind {
        val lower = rawError?.lowercase().orEmpty()
        return when {
            "permission" in lower || "record_audio" in lower || "denied" in lower ->
                RecoveryKind.PERMISSION_REQUIRED
            "invalid api key" in lower || "401" in lower || "403" in lower || "unauthenticated" in lower ->
                RecoveryKind.AUTH_OR_KEY_ERROR
            "quota" in lower || "429" in lower || "rate limit" in lower || "resource_exhausted" in lower ->
                RecoveryKind.QUOTA_EXCEEDED
            "model unavailable" in lower || "404" in lower || "not configured" in lower || "unavailable" in lower ->
                RecoveryKind.UNAVAILABLE_SERVICE
            "timeout" in lower || "timed out" in lower || "socket" in lower ||
                "connection" in lower || "reset" in lower || "500" in lower ||
                "502" in lower || "503" in lower || "504" in lower ||
                "network" in lower || "offline" in lower || "unknownhost" in lower ->
                RecoveryKind.TRANSIENT_NETWORK
            else -> RecoveryKind.UNKNOWN_ERROR
        }
    }

    fun planSessionRecovery(
        rawError: String?,
        attemptsAlreadyMade: Int,
        isTransientHint: Boolean,
        isDestructiveAction: Boolean = false
    ): RecoveryDecision {
        val kind = classify(rawError)
        val canRetryKind = isTransientHint && kind == RecoveryKind.TRANSIENT_NETWORK
        if (isDestructiveAction || !canRetryKind || attemptsAlreadyMade >= MAX_TRANSIENT_RETRIES) {
            val msg = when (kind) {
                RecoveryKind.PERMISSION_REQUIRED -> "This operation needs your permission."
                RecoveryKind.AUTH_OR_KEY_ERROR -> "API key or authentication needs attention in API Vault."
                RecoveryKind.QUOTA_EXCEEDED -> "AI service rate limit reached. Please wait a moment and try again."
                RecoveryKind.UNAVAILABLE_SERVICE -> "Service is currently unavailable. Check provider setup in Profile."
                RecoveryKind.TRANSIENT_NETWORK -> "Connection could not be restored. Check your internet and retry."
                RecoveryKind.UNKNOWN_ERROR -> "I couldn't complete that action. Check the details and try again."
            }
            return RecoveryDecision(
                kind = kind,
                shouldRetry = false,
                delayMs = 0L,
                attemptNumber = attemptsAlreadyMade,
                maxAttempts = MAX_TRANSIENT_RETRIES,
                userMessage = msg
            )
        }
        val nextAttempt = attemptsAlreadyMade + 1
        val delay = BACKOFF_MS[(nextAttempt - 1).coerceIn(0, BACKOFF_MS.lastIndex)]
        return RecoveryDecision(
            kind = kind,
            shouldRetry = true,
            delayMs = delay,
            attemptNumber = nextAttempt,
            maxAttempts = MAX_TRANSIENT_RETRIES,
            userMessage = "Connection interrupted. Reconnecting... ($nextAttempt/$MAX_TRANSIENT_RETRIES)"
        )
    }

    const val MSG_CHECKING = "Checking the service..."
    const val MSG_RESTORED = "The connection has been restored."
}
