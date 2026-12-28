package org.nayagram.mirahai.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class ApprovalWaiterRegistryTest {
    @Test
    fun replacingWithNoWaiterReleasesPreviousBlockingCaller() {
        val registry = ApprovalWaiterRegistry()
        val approved = AtomicBoolean(true)
        val latch = CountDownLatch(1)

        registry.replace("first", approved to latch)
        registry.replace("second", null)

        assertTrue("Previous waiter must be released", latch.await(1, TimeUnit.SECONDS))
        assertFalse("Replacement is not an approval", approved.get())
        assertFalse("A waiter-less request cannot complete the old waiter", registry.complete("second", true))
    }

    @Test
    fun staleApprovalIdCannotDecideNewWaiter() {
        val registry = ApprovalWaiterRegistry()
        val oldDecision = AtomicBoolean(false)
        val oldLatch = CountDownLatch(1)
        val newDecision = AtomicBoolean(false)
        val newLatch = CountDownLatch(1)

        registry.replace("old", oldDecision to oldLatch)
        registry.replace("new", newDecision to newLatch)

        assertFalse(registry.complete("old", approved = true))
        assertTrue(oldLatch.await(1, TimeUnit.SECONDS))
        assertFalse(oldDecision.get())
        assertFalse(newLatch.count == 0L)
        assertTrue(registry.complete("new", approved = true))
        assertTrue(newLatch.await(1, TimeUnit.SECONDS))
        assertTrue(newDecision.get())
    }

    @Test
    fun cancellationAndClearReleaseOnlyCurrentWaiterAsDenied() {
        val registry = ApprovalWaiterRegistry()
        val decision = AtomicBoolean(true)
        val latch = CountDownLatch(1)
        registry.replace("active", decision to latch)

        assertTrue(registry.complete("active", approved = false))
        assertTrue(latch.await(1, TimeUnit.SECONDS))
        assertFalse(decision.get())
        assertFalse(registry.complete("active", approved = true))

        val clearedDecision = AtomicBoolean(true)
        val clearedLatch = CountDownLatch(1)
        registry.replace("cleared", clearedDecision to clearedLatch)
        registry.clear()
        assertTrue(clearedLatch.await(1, TimeUnit.SECONDS))
        assertFalse(clearedDecision.get())
        assertFalse(registry.clearIfCurrent("cleared"))
    }

    @Test
    fun cleanupForOldRequestCannotClearNewWaiter() {
        val registry = ApprovalWaiterRegistry()
        val oldLatch = CountDownLatch(1)
        val newDecision = AtomicBoolean(false)
        val newLatch = CountDownLatch(1)
        registry.replace("old", AtomicBoolean(false) to oldLatch)
        registry.replace("new", newDecision to newLatch)

        assertFalse(registry.clearIfCurrent("old"))
        assertTrue(newLatch.count == 1L)
        assertTrue(registry.complete("new", approved = true))
        assertTrue(newDecision.get())
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankApprovalIdIsRejected() {
        val registry = ApprovalWaiterRegistry()
        registry.replace("   ", null)
    }

    @Test
    fun repeatedCompleteAndClearCallsReturnFalseAfterFirstRelease() {
        val registry = ApprovalWaiterRegistry()
        val decision = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        registry.replace("once", decision to latch)

        assertTrue(registry.complete("once", approved = true))
        assertTrue(decision.get())
        assertTrue(latch.await(1, TimeUnit.SECONDS))
        assertFalse(registry.complete("once", approved = false))
        assertFalse(registry.clearIfCurrent("once"))
    }

    @Test
    fun concurrentReplaceCompleteAndClearNeverLeaveWaitersBlocked() {
        repeat(40) { iteration ->
            val registry = ApprovalWaiterRegistry()
            val firstDecision = AtomicBoolean(true)
            val firstLatch = CountDownLatch(1)
            val secondDecision = AtomicBoolean(false)
            val secondLatch = CountDownLatch(1)
            registry.replace("first-$iteration", firstDecision to firstLatch)

            val start = CountDownLatch(1)
            val pool = Executors.newFixedThreadPool(3)
            try {
                val replaceJob = pool.submit {
                    check(start.await(5, TimeUnit.SECONDS))
                    registry.replace("second-$iteration", secondDecision to secondLatch)
                }
                val completeFirstJob = pool.submit<Boolean> {
                    check(start.await(5, TimeUnit.SECONDS))
                    registry.complete("first-$iteration", approved = true)
                }
                val clearJob = pool.submit {
                    check(start.await(5, TimeUnit.SECONDS))
                    registry.clear()
                }
                start.countDown()
                replaceJob.get(5, TimeUnit.SECONDS)
                completeFirstJob.get(5, TimeUnit.SECONDS)
                clearJob.get(5, TimeUnit.SECONDS)
                // Always clear once more so whichever waiter won the race is guaranteed released.
                registry.clear()

                assertTrue("First waiter must release on iteration $iteration", firstLatch.await(2, TimeUnit.SECONDS))
                assertTrue("Second waiter must release on iteration $iteration", secondLatch.await(2, TimeUnit.SECONDS))
            } finally {
                start.countDown()
                pool.shutdownNow()
            }
        }
    }
}
