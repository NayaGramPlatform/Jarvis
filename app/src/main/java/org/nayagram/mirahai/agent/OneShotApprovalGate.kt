package org.nayagram.mirahai.agent

import java.security.MessageDigest
import java.util.UUID

/**
 * One-shot approval store for actions that require a trusted Android UI decision.
 *
 * The approval ID must remain inside the app/UI layer. Never expose it to the
 * model or accept an approval ID from model-generated tool arguments.
 */
class OneShotApprovalGate(
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L },
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    data class PendingApproval internal constructor(
        val approvalId: String,
        val toolId: String,
        val displayDescription: String,
        val expiresAtMillis: Long,
        val exactContentPreview: String? = null,
    )

    data class ApprovedAction internal constructor(
        val toolId: String,
        val arguments: Map<String, String>,
    )

    private data class Entry(
        val toolId: String,
        val arguments: Map<String, String>,
        val fingerprint: String,
        val expiresAtMillis: Long,
        var approved: Boolean = false,
    )

    private val entries = LinkedHashMap<String, Entry>()
    // Never recycle an approval ID during this gate's lifetime: a delayed UI
    // callback from an older dialog must not target a newer request.
    private val issuedApprovalIds = HashSet<String>()

    init {
        require(ttlMillis in 1..MAX_TTL_MILLIS) { "Approval lifetime must be between 1 ms and 2 minutes." }
    }

    @Synchronized
    fun stage(call: AgentToolCall, displayDescription: String, exactContentPreview: String? = null): PendingApproval {
        require(call.toolId.isNotBlank()) { "Tool ID must not be blank." }
        val safeDescription = displayDescription
            .filterNot { it.isISOControl() }
            .trim()
            .replace(Regex("\\s+"), " ")
            .take(MAX_DESCRIPTION_LENGTH)
        require(safeDescription.isNotBlank()) { "Approval description must contain visible text." }
        val risk = ToolRiskClassifier.riskFor(call.toolId)
        require(risk != null && ToolRiskClassifier.requiresTrustedApproval(call.toolId)) {
            "Only registered consequential tools may enter the approval gate."
        }
        purgeExpired()

        // Keep only the newest pending request to prevent stale approvals stacking up.
        entries.clear()
        val id = newId()
        require(id.isNotBlank() && issuedApprovalIds.add(id)) {
            "Approval ID must be unique and non-blank for this gate lifetime."
        }
        val snapshot = immutableSnapshot(call.arguments)
        val expiry = Math.addExact(nowMillis(), ttlMillis)
        entries[id] = Entry(call.toolId, snapshot, fingerprint(call.toolId, snapshot), expiry)
        return PendingApproval(id, call.toolId, safeDescription, expiry, exactContentPreview?.take(520))
    }

    /** Called only by a trusted in-app Approve button handler. */
    @Synchronized
    fun approveFromTrustedUi(approvalId: String): Boolean {
        purgeExpired()
        val entry = entries[approvalId] ?: return false
        entry.approved = true
        return true
    }

    /**
     * Consumes approval exactly once and only for the same tool and arguments.
     * Any mismatch, expiry, cancellation, or replay fails closed.
     */
    @Synchronized
    fun consume(approvalId: String, call: AgentToolCall): ApprovedAction? {
        purgeExpired()
        // A premature consume attempt must not destroy a still-pending request.
        // Keep it available for the trusted UI to approve; once approved, consume
        // removes it before validating the supplied call so mismatches and replays
        // both fail closed.
        val entry = entries[approvalId] ?: return null
        if (!entry.approved) return null
        entries.remove(approvalId)
        if (entry.toolId != call.toolId) return null

        val supplied = fingerprint(call.toolId, call.arguments)
        if (!MessageDigest.isEqual(
                entry.fingerprint.toByteArray(Charsets.UTF_8),
                supplied.toByteArray(Charsets.UTF_8),
            )
        ) return null

        return ApprovedAction(entry.toolId, immutableSnapshot(entry.arguments))
    }

    @Synchronized
    fun cancel(approvalId: String) {
        entries.remove(approvalId)
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    private fun immutableSnapshot(arguments: Map<String, String>): Map<String, String> =
        java.util.Collections.unmodifiableMap(LinkedHashMap(arguments))

    private fun purgeExpired() {
        val now = nowMillis()
        val iterator = entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value.expiresAtMillis <= now) iterator.remove()
        }
    }

    private fun fingerprint(toolId: String, arguments: Map<String, String>): String {
        val canonical = buildString {
            append(toolId.length).append(':').append(toolId)
            arguments.toSortedMap().forEach { (key, value) ->
                append('|').append(key.length).append(':').append(key)
                append('=').append(value.length).append(':').append(value)
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val DEFAULT_TTL_MILLIS = 30_000L
        const val MAX_TTL_MILLIS = 120_000L
        const val MAX_DESCRIPTION_LENGTH = 160
    }
}
