package org.nayagram.mirahai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class OneShotApprovalGateTest {

    @Test
    fun approvalDescriptionIsSanitizedAndLengthLimited() {
        val gate = OneShotApprovalGate(newId = { "approval-safe-description" })
        val pending = gate.stage(
            AgentToolCall("open_url", mapOf("url" to "https://example.com")),
            "  Open\n  example.com\u0000  " + "x".repeat(200),
        )

        assertFalse(pending.displayDescription.any { it.isISOControl() })
        assertTrue(pending.displayDescription.startsWith("Open example.com"))
        assertEquals(OneShotApprovalGate.MAX_DESCRIPTION_LENGTH, pending.displayDescription.length)
    }

    @Test
    fun approvalDescriptionContainingOnlyControlCharactersIsRejected() {
        val gate = OneShotApprovalGate(newId = { "approval-control-description" })
        assertThrows(IllegalArgumentException::class.java) {
            gate.stage(AgentToolCall("open_url", mapOf("url" to "https://example.com")), "\u0000\n\t")
        }
    }

    @Test
    fun approvalGateRejectsReadOnlyAndUnknownTools() {
        val gate = OneShotApprovalGate(newId = { "approval-invalid-tool" })

        assertThrows(IllegalArgumentException::class.java) {
            gate.stage(AgentToolCall("inspect_screen", emptyMap()), "Inspect screen")
        }
        assertThrows(IllegalArgumentException::class.java) {
            gate.stage(AgentToolCall("unknown_tool", emptyMap()), "Run unknown tool")
        }
    }

    @Test
    fun approvalIsBoundToExactToolAndArgumentsAndConsumedOnce() {
        var now = 1_000L
        val gate = OneShotApprovalGate(
            ttlMillis = 10_000L,
            nowMillis = { now },
            newId = { "approval-1" },
        )
        val call = AgentToolCall("open_url", mapOf("url" to "https://example.com"))
        val pending = gate.stage(call, "Open example.com")

        assertTrue(gate.approveFromTrustedUi(pending.approvalId))
        val approved = gate.consume(pending.approvalId, call)

        assertEquals("open_url", approved?.toolId)
        assertEquals(mapOf("url" to "https://example.com"), approved?.arguments)
        assertNull(gate.consume(pending.approvalId, call))
    }

    @Test
    fun mismatchedArgumentsCannotReuseApproval() {
        val gate = OneShotApprovalGate(newId = { "approval-2" })
        val original = AgentToolCall("open_url", mapOf("url" to "https://safe.example"))
        val changed = AgentToolCall("open_url", mapOf("url" to "https://other.example"))
        val pending = gate.stage(original, "Open safe.example")

        assertTrue(gate.approveFromTrustedUi(pending.approvalId))
        assertNull(gate.consume(pending.approvalId, changed))
        assertNull(gate.consume(pending.approvalId, original))
    }

    @Test
    fun expiredApprovalCannotBeApprovedOrConsumed() {
        var now = 50L
        val gate = OneShotApprovalGate(
            ttlMillis = 100L,
            nowMillis = { now },
            newId = { "approval-3" },
        )
        val call = AgentToolCall("set_alarm", mapOf("hour" to "7"))
        val pending = gate.stage(call, "Set an alarm")

        now = 150L
        assertFalse(gate.approveFromTrustedUi(pending.approvalId))
        assertNull(gate.consume(pending.approvalId, call))
    }

    @Test
    fun cancelledApprovalCannotBeConsumed() {
        val gate = OneShotApprovalGate(newId = { "approval-4" })
        val call = AgentToolCall("call_contact", mapOf("name" to "Alex"))
        val pending = gate.stage(call, "Call Alex")

        gate.cancel(pending.approvalId)

        assertFalse(gate.approveFromTrustedUi(pending.approvalId))
        assertNull(gate.consume(pending.approvalId, call))
    }

    @Test
    fun stagingNewApprovalInvalidatesPreviousPendingRequest() {
        var id = 0
        val gate = OneShotApprovalGate(newId = { "approval-5-${++id}" })
        val first = gate.stage(AgentToolCall("open_url", mapOf("url" to "https://one.example")), "Open one")
        val secondCall = AgentToolCall("open_url", mapOf("url" to "https://two.example"))
        val second = gate.stage(secondCall, "Open two")

        assertFalse(gate.approveFromTrustedUi(first.approvalId))
        assertTrue(gate.approveFromTrustedUi(second.approvalId))
        assertEquals(secondCall.arguments, gate.consume(second.approvalId, secondCall)?.arguments)
    }

    @Test
    fun approvalCannotBeConsumedForDifferentTool() {
        val gate = OneShotApprovalGate(newId = { "approval-wrong-tool" })
        val original = AgentToolCall("open_url", mapOf("url" to "https://safe.example"))
        val otherTool = AgentToolCall("call_contact", mapOf("name" to "Alex"))
        val pending = gate.stage(original, "Open safe.example")

        assertTrue(gate.approveFromTrustedUi(pending.approvalId))
        assertNull(gate.consume(pending.approvalId, otherTool))
        assertNull(gate.consume(pending.approvalId, original))
    }

    @Test
    fun pendingRequestCannotBeConsumedBeforeTrustedApproval() {
        val gate = OneShotApprovalGate(newId = { "approval-not-yet-approved" })
        val call = AgentToolCall("set_timer", mapOf("seconds" to "60"))
        val pending = gate.stage(call, "Set a timer")

        // Repeated premature attempts must not consume or invalidate the request.
        assertNull(gate.consume(pending.approvalId, call))
        assertNull(gate.consume(pending.approvalId, call))
        assertTrue(gate.approveFromTrustedUi(pending.approvalId))
        assertEquals(call.arguments, gate.consume(pending.approvalId, call)?.arguments)
        assertNull(gate.consume(pending.approvalId, call))
    }

    @Test
    fun stagedArgumentsAreAnImmutableSnapshotOfCallerInput() {
        val mutableArguments = linkedMapOf("url" to "https://original.example")
        val gate = OneShotApprovalGate(newId = { "approval-snapshot" })
        val call = AgentToolCall("open_url", mutableArguments)
        val pending = gate.stage(call, "Open original.example")

        mutableArguments["url"] = "https://changed.example"
        assertTrue(gate.approveFromTrustedUi(pending.approvalId))
        val unchangedApprovedCall = AgentToolCall(
            "open_url",
            mapOf("url" to "https://original.example"),
        )
        val approved = gate.consume(pending.approvalId, unchangedApprovedCall)

        assertEquals("https://original.example", approved?.arguments?.get("url"))
        assertTrue(runCatching {
            @Suppress("UNCHECKED_CAST")
            (approved!!.arguments as MutableMap<String, String>)["url"] = "https://tampered.example"
        }.isFailure)
    }


    @Test
    fun clearingGateInvalidatesAlreadyApprovedAction() {
        val gate = OneShotApprovalGate(newId = { "approval-cleared" })
        val call = AgentToolCall("set_timer", mapOf("seconds" to "90"))
        val pending = gate.stage(call, "Set a timer")

        assertTrue(gate.approveFromTrustedUi(pending.approvalId))
        gate.clear()

        assertNull(gate.consume(pending.approvalId, call))
        assertFalse(gate.approveFromTrustedUi(pending.approvalId))
    }

    @Test
    fun approvalExpiresEvenIfTrustedUiApprovedBeforeExpiry() {
        var now = 1_000L
        val gate = OneShotApprovalGate(
            ttlMillis = 500L,
            nowMillis = { now },
            newId = { "approval-expired-after-approve" },
        )
        val call = AgentToolCall("open_app", mapOf("app_name" to "Calculator"))
        val pending = gate.stage(call, "Open Calculator")

        assertTrue(gate.approveFromTrustedUi(pending.approvalId))
        now = 1_500L

        assertNull(gate.consume(pending.approvalId, call))
    }

    @Test
    fun stagingAnotherRequestInvalidatesPreviouslyApprovedRequest() {
        var id = 0
        val gate = OneShotApprovalGate(newId = { id += 1; "approval-$id" })
        val firstCall = AgentToolCall("open_url", mapOf("url" to "https://first.example"))
        val first = gate.stage(firstCall, "Open first.example")
        assertTrue(gate.approveFromTrustedUi(first.approvalId))

        val secondCall = AgentToolCall("set_timer", mapOf("seconds" to "30"))
        val second = gate.stage(secondCall, "Set a timer")

        assertNull(gate.consume(first.approvalId, firstCall))
        assertFalse(gate.approveFromTrustedUi(first.approvalId))
        assertTrue(gate.approveFromTrustedUi(second.approvalId))
        assertEquals(secondCall.arguments, gate.consume(second.approvalId, secondCall)?.arguments)
    }


    @Test
    fun approvalIdsCannotBeReusedAfterCancellation() {
        val gate = OneShotApprovalGate(newId = { "reused-approval-id" })
        val call = AgentToolCall("set_timer", mapOf("seconds" to "15"))
        val first = gate.stage(call, "Set a timer")
        gate.cancel(first.approvalId)

        assertThrows(IllegalArgumentException::class.java) {
            gate.stage(call, "Set another timer")
        }
    }

    @Test
    fun concurrentConsumersCanUseOneApprovalOnlyOnce() {
        val gate = OneShotApprovalGate(newId = { "approval-concurrent-consume" })
        val call = AgentToolCall("open_url", mapOf("url" to "https://example.com"))
        val pending = gate.stage(call, "Open example.com")
        assertTrue(gate.approveFromTrustedUi(pending.approvalId))

        val workerCount = 12
        val ready = java.util.concurrent.CountDownLatch(workerCount)
        val start = java.util.concurrent.CountDownLatch(1)
        val pool = java.util.concurrent.Executors.newFixedThreadPool(workerCount)
        try {
            val attempts = (1..workerCount).map {
                pool.submit<Boolean> {
                    ready.countDown()
                    check(start.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    gate.consume(pending.approvalId, call) != null
                }
            }

            assertTrue("All consumers should be ready", ready.await(5, java.util.concurrent.TimeUnit.SECONDS))
            start.countDown()
            val successfulConsumes = attempts.count { it.get(5, java.util.concurrent.TimeUnit.SECONDS) }
            assertEquals("Exactly one concurrent consumer may win", 1, successfulConsumes)
            assertNull(gate.consume(pending.approvalId, call))
        } finally {
            start.countDown()
            pool.shutdownNow()
        }
    }

    @Test
    fun cancellingApprovedActionWinsAgainstLaterConsume() {
        val gate = OneShotApprovalGate(newId = { "approval-cancel-after-approve" })
        val call = AgentToolCall("set_timer", mapOf("seconds" to "45"))
        val pending = gate.stage(call, "Set a timer")

        assertTrue(gate.approveFromTrustedUi(pending.approvalId))
        gate.cancel(pending.approvalId)

        assertNull(gate.consume(pending.approvalId, call))
    }
    @Test
    fun concurrentApprovalAndCancellationCannotLeaveConsumableEntry() {
        repeat(40) { iteration ->
            val gate = OneShotApprovalGate(newId = { "approval-approve-cancel-$iteration" })
            val call = AgentToolCall("set_timer", mapOf("seconds" to "20"))
            val pending = gate.stage(call, "Set a timer")
            val start = java.util.concurrent.CountDownLatch(1)
            val pool = java.util.concurrent.Executors.newFixedThreadPool(2)
            try {
                val approve = pool.submit<Boolean> {
                    check(start.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    gate.approveFromTrustedUi(pending.approvalId)
                }
                val cancel = pool.submit {
                    check(start.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    gate.cancel(pending.approvalId)
                }
                start.countDown()
                approve.get(5, java.util.concurrent.TimeUnit.SECONDS)
                cancel.get(5, java.util.concurrent.TimeUnit.SECONDS)

                // Regardless of lock acquisition order, cancellation has removed
                // the entry before any later execution attempt can consume it.
                assertNull("Iteration $iteration must remain cancelled",
                    gate.consume(pending.approvalId, call))
            } finally {
                start.countDown()
                pool.shutdownNow()
            }
        }
    }

    @Test
    fun concurrentCancellationAndConsumptionNeverPermitReplay() {
        repeat(40) { iteration ->
            val gate = OneShotApprovalGate(newId = { "approval-cancel-consume-$iteration" })
            val call = AgentToolCall("open_url", mapOf("url" to "https://example.com"))
            val pending = gate.stage(call, "Open example.com")
            assertTrue(gate.approveFromTrustedUi(pending.approvalId))

            val start = java.util.concurrent.CountDownLatch(1)
            val pool = java.util.concurrent.Executors.newFixedThreadPool(2)
            try {
                val consume = pool.submit<Boolean> {
                    check(start.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    gate.consume(pending.approvalId, call) != null
                }
                val cancel = pool.submit {
                    check(start.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    gate.cancel(pending.approvalId)
                }
                start.countDown()
                consume.get(5, java.util.concurrent.TimeUnit.SECONDS)
                cancel.get(5, java.util.concurrent.TimeUnit.SECONDS)

                assertNull("Iteration $iteration must not allow replay",
                    gate.consume(pending.approvalId, call))
            } finally {
                start.countDown()
                pool.shutdownNow()
            }
        }
    }

}}
