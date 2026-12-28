package org.nayagram.mirahai.tools

import org.nayagram.mirahai.agent.ActionIdempotencyClass
import org.nayagram.mirahai.agent.TaskExecutionStatus
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Task-scoped, privacy-safe duplicate-action guard.
 *
 * Uses a random per-task HMAC-SHA256 key so sensitive inputs (such as
 * `type_text` contents) are never stored in memory, signatures, or logs, while
 * still preventing repeated identical consequential actions even when read-only
 * tools like `inspect_screen` or `wait` run in between.
 */
class ActionDeduplicationLedger(
    keyBytes: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) },
) {
    data class Record(
        val digest: String,
        val tool: String,
        val dispatched: Boolean,
        val status: TaskExecutionStatus,
    )

    private var activeKeyBytes: ByteArray = keyBytes.copyOf()
    private val recordsByDigest = HashMap<String, Record>()

    @Synchronized
    fun fingerprint(tool: String, canonicalArgs: Map<String, String>): String {
        val mac = Mac.getInstance(HMAC_ALGORITHM).apply {
            init(SecretKeySpec(activeKeyBytes, HMAC_ALGORITHM))
        }
        val canonical = buildString {
            append(tool.length).append(':').append(tool)
            canonicalArgs.toSortedMap().forEach { (k, v) ->
                append('|').append(k.length).append(':').append(k)
                append('=').append(v.length).append(':').append(v)
            }
        }
        return mac.doFinal(canonical.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun shouldBlockDuplicate(
        idempotencyClass: ActionIdempotencyClass,
        digest: String,
    ): Record? {
        if (idempotencyClass != ActionIdempotencyClass.NON_IDEMPOTENT) return null
        val existing = recordsByDigest[digest] ?: return null
        // Block any second attempt after a non-idempotent action was dispatched
        // (including VERIFICATION_REQUIRED, PARTIAL_SUCCESS, or SUCCESS).
        return if (existing.dispatched) existing else null
    }

    @Synchronized
    fun record(
        digest: String,
        tool: String,
        dispatched: Boolean,
        status: TaskExecutionStatus,
    ) {
        recordsByDigest[digest] = Record(
            digest = digest,
            tool = tool,
            dispatched = dispatched,
            status = status,
        )
    }

    @Synchronized
    fun clear(rotateKey: Boolean = true) {
        recordsByDigest.clear()
        if (rotateKey) {
            activeKeyBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        }
    }

    companion object {
        private const val HMAC_ALGORITHM = "HmacSHA256"
    }
}
