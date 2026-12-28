package org.nayagram.mirahai.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Test
import org.nayagram.mirahai.agent.ActionIdempotencyClass
import org.nayagram.mirahai.agent.TaskExecutionStatus

class ActionDeduplicationLedgerTest {

    @Test
    fun blocksDuplicateNonIdempotentActionAfterDispatchEvenIfUncertain() {
        val ledger = ActionDeduplicationLedger(keyBytes = ByteArray(16) { 7 })
        val digest = ledger.fingerprint("tap", mapOf("number" to "4", "label" to "Send"))

        assertNull(ledger.shouldBlockDuplicate(ActionIdempotencyClass.NON_IDEMPOTENT, digest))
        ledger.record(digest, "tap", dispatched = true, status = TaskExecutionStatus.VERIFICATION_REQUIRED)

        val blocked = ledger.shouldBlockDuplicate(ActionIdempotencyClass.NON_IDEMPOTENT, digest)
        assertNotNull(blocked)
        assertEquals(TaskExecutionStatus.VERIFICATION_REQUIRED, blocked!!.status)
    }

    @Test
    fun neverBlocksReadOnlyOrIdempotentStateActions() {
        val ledger = ActionDeduplicationLedger(keyBytes = ByteArray(16) { 3 })
        val digest = ledger.fingerprint("scroll", mapOf("direction" to "down"))
        ledger.record(digest, "scroll", dispatched = true, status = TaskExecutionStatus.SUCCESS)

        assertNull(ledger.shouldBlockDuplicate(ActionIdempotencyClass.IDEMPOTENT_STATE, digest))
        assertNull(ledger.shouldBlockDuplicate(ActionIdempotencyClass.READ_ONLY, digest))
    }

    @Test
    fun distinguishesDifferentTypeTextPayloadsWithoutStoringRawText() {
        val ledger = ActionDeduplicationLedger(keyBytes = ByteArray(16) { 11 })
        val secretA = "private-draft-alpha"
        val secretB = "private-draft-beta"
        val digestA = ledger.fingerprint("type_text", mapOf("label" to "Search", "text" to secretA))
        val digestB = ledger.fingerprint("type_text", mapOf("label" to "Search", "text" to secretB))

        assertNotEquals(digestA, digestB)
        ledger.record(digestA, "type_text", dispatched = true, status = TaskExecutionStatus.SUCCESS)
        val record = ledger.shouldBlockDuplicate(ActionIdempotencyClass.NON_IDEMPOTENT, digestA)
        assertNotNull(record)
        assertFalse(record.toString().contains(secretA))
        assertNull(ledger.shouldBlockDuplicate(ActionIdempotencyClass.NON_IDEMPOTENT, digestB))
    }

    @Test
    fun clearRemovesRecordsAndRotatesKey() {
        val ledger = ActionDeduplicationLedger(keyBytes = ByteArray(16) { 5 })
        val before = ledger.fingerprint("set_alarm", mapOf("hour" to "6", "minute" to "30"))
        ledger.record(before, "set_alarm", dispatched = true, status = TaskExecutionStatus.VERIFICATION_REQUIRED)

        ledger.clear(rotateKey = true)
        assertNull(ledger.shouldBlockDuplicate(ActionIdempotencyClass.NON_IDEMPOTENT, before))
        val after = ledger.fingerprint("set_alarm", mapOf("hour" to "6", "minute" to "30"))
        assertNotEquals(before, after)
    }
}
