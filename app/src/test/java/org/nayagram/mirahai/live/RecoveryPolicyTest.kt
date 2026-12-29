package org.nayagram.mirahai.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryPolicyTest {

    @Test
    fun retriesTransientNetworkUpToBoundWithBackoff() {
        val d1 = RecoveryPolicy.planSessionRecovery("Socket timeout", 0, isTransientHint = true)
        val d2 = RecoveryPolicy.planSessionRecovery("Connection reset", 1, isTransientHint = true)
        val d3 = RecoveryPolicy.planSessionRecovery("503 unavailable", 2, isTransientHint = true)
        val d4 = RecoveryPolicy.planSessionRecovery("Socket timeout", 3, isTransientHint = true)

        assertTrue(d1.shouldRetry)
        assertTrue(d2.shouldRetry)
        assertTrue(d3.shouldRetry)
        assertFalse(d4.shouldRetry)
        assertTrue(d1.delayMs < d2.delayMs && d2.delayMs < d3.delayMs)
        assertEquals(RecoveryPolicy.MAX_TRANSIENT_RETRIES, d3.attemptNumber)
    }

    @Test
    fun neverRetriesAuthPermissionQuotaOrDestructiveActions() {
        val auth = RecoveryPolicy.planSessionRecovery("401 Invalid API key", 0, isTransientHint = true)
        val perm = RecoveryPolicy.planSessionRecovery("RECORD_AUDIO permission denied", 0, isTransientHint = true)
        val quota = RecoveryPolicy.planSessionRecovery("429 quota exceeded", 0, isTransientHint = true)
        val destructive = RecoveryPolicy.planSessionRecovery("timeout", 0, isTransientHint = true, isDestructiveAction = true)

        assertFalse(auth.shouldRetry)
        assertFalse(perm.shouldRetry)
        assertFalse(quota.shouldRetry)
        assertFalse(destructive.shouldRetry)
        assertEquals(RecoveryKind.PERMISSION_REQUIRED, perm.kind)
        assertEquals("This operation needs your permission.", perm.userMessage)
    }
}
