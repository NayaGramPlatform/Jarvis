package org.nayagram.mirahai.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolDispatchGuardTest {
    @Test
    fun rejectsUnknownToolsDistinctly() {
        val decision = ToolDispatchGuard.evaluate(
            toolName = "shell_exec",
            arguments = mapOf("user_confirmed" to "true"),
            cancelled = false,
            trustedApprovalVerifier = { _, _ -> true }
        )
        assertTrue(decision is ToolDispatchGuard.Decision.Denied)
        assertEquals("unknown_tool", (decision as ToolDispatchGuard.Decision.Denied).error)
    }

    @Test
    fun cancelsImmediatelyWhenStopped() {
        val decision = ToolDispatchGuard.evaluate(
            toolName = "inspect_screen",
            arguments = emptyMap(),
            cancelled = true
        )
        assertTrue(decision is ToolDispatchGuard.Decision.Denied)
        assertEquals("cancelled", (decision as ToolDispatchGuard.Decision.Denied).error)
    }

    @Test
    fun allowsReadOnlyToolsWithoutApproval() {
        listOf("inspect_screen", "wait", "task_done").forEach { tool ->
            val decision = ToolDispatchGuard.evaluate(tool, emptyMap(), cancelled = false)
            assertEquals(ToolDispatchGuard.Decision.Allowed, decision)
        }
    }

    @Test
    fun failsClosedWithoutTrustedApprovalIgnoringModelConsentFields() {
        val decision = ToolDispatchGuard.evaluate(
            toolName = "call_contact",
            arguments = mapOf("name" to "Mom", "userConfirmed" to "true", "approved" to "true"),
            cancelled = false,
            trustedApprovalVerifier = null
        )
        assertTrue(decision is ToolDispatchGuard.Decision.Denied)
        assertEquals("approval_required", (decision as ToolDispatchGuard.Decision.Denied).error)
    }

    @Test
    fun allowsConsequentialToolOnlyWhenTrustedVerifierApprovesOnce() {
        var consumed = false
        val verifier: (String, Map<String, String>) -> Boolean = { tool, args ->
            if (!consumed && tool == "open_url" && args["url"] == "https://example.com") {
                consumed = true
                true
            } else {
                false
            }
        }
        val first = ToolDispatchGuard.evaluate(
            "open_url",
            mapOf("url" to "https://example.com"),
            cancelled = false,
            trustedApprovalVerifier = verifier
        )
        val replay = ToolDispatchGuard.evaluate(
            "open_url",
            mapOf("url" to "https://example.com"),
            cancelled = false,
            trustedApprovalVerifier = verifier
        )
        assertEquals(ToolDispatchGuard.Decision.Allowed, first)
        assertTrue(replay is ToolDispatchGuard.Decision.Denied)
        assertEquals("approval_required", (replay as ToolDispatchGuard.Decision.Denied).error)
    }

    @Test
    fun deniesConsequentialActionWhenTrustedVerifierThrows() {
        val decision = ToolDispatchGuard.evaluate(
            toolName = "open_url",
            arguments = mapOf("url" to "https://example.com"),
            cancelled = false,
            trustedApprovalVerifier = { _, _ -> error("approval UI unavailable") }
        )
        assertTrue(decision is ToolDispatchGuard.Decision.Denied)
        assertEquals("approval_required", (decision as ToolDispatchGuard.Decision.Denied).error)
    }

    @Test
    fun passesExactToolAndArgumentsToTrustedVerifier() {
        val expected = mapOf("url" to "https://example.com")
        var receivedTool = ""
        var receivedArguments: Map<String, String>? = null
        val decision = ToolDispatchGuard.evaluate(
            toolName = " open_url ",
            arguments = expected,
            cancelled = false,
            trustedApprovalVerifier = { tool, args ->
                receivedTool = tool
                receivedArguments = args
                true
            }
        )
        assertEquals(ToolDispatchGuard.Decision.Allowed, decision)
        assertEquals("open_url", receivedTool)
        assertEquals(expected, receivedArguments)
    }
}
