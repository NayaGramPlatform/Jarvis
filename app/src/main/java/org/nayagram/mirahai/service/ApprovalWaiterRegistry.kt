package org.nayagram.mirahai.service

import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure-JVM lifecycle owner for the single blocking approval waiter.
 *
 * Replacing a pending request always releases its predecessor, including when
 * the replacement has no blocking waiter. Completion is keyed by approval ID
 * so a delayed callback for an older dialog cannot decide a newer request.
 */
internal class ApprovalWaiterRegistry {
    data class Waiter(
        val approved: AtomicBoolean = AtomicBoolean(false),
        val latch: CountDownLatch = CountDownLatch(1),
    )

    private data class Active(val approvalId: String, val waiter: Waiter)

    private var active: Active? = null

    @Synchronized
    fun replace(approvalId: String, waiter: Pair<AtomicBoolean, CountDownLatch>?) {
        require(approvalId.isNotBlank()) { "Approval ID must not be blank." }
        release(active, approved = false)
        active = waiter?.let { (decision, latch) ->
            Active(approvalId, Waiter(decision, latch))
        }
    }

    @Synchronized
    fun complete(approvalId: String, approved: Boolean): Boolean {
        val current = active ?: return false
        if (current.approvalId != approvalId) return false
        active = null
        release(current, approved)
        return true
    }

    @Synchronized
    fun clearIfCurrent(approvalId: String): Boolean {
        val current = active ?: return false
        if (current.approvalId != approvalId) return false
        active = null
        release(current, approved = false)
        return true
    }

    @Synchronized
    fun clear() {
        release(active, approved = false)
        active = null
    }

    private fun release(active: Active?, approved: Boolean) {
        active?.waiter?.let { waiter ->
            waiter.approved.set(approved)
            waiter.latch.countDown()
        }
    }
}
