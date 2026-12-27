package org.nayagram.mirahai.agent

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CancellationException

class AgentToolRegistryTest {

    private class FakeTool(
        override val spec: AgentToolSpec,
        private val validation: (Map<String, String>) -> String? = { null },
        private val action: suspend (Map<String, String>) -> AgentToolResult = {
            AgentToolResult.Success("executed")
        },
    ) : JarvisAgentTool {
        var executeCount = 0
        var lastArguments: Map<String, String>? = null

        override fun validate(arguments: Map<String, String>): String? =
            validation(arguments)

        override suspend fun execute(arguments: Map<String, String>): AgentToolResult {
            executeCount++
            lastArguments = arguments
            return action(arguments)
        }
    }

    @Test
    fun unknownToolIsRejectedWithoutConfirmationOrExecution() = runBlocking {
        var confirmationCount = 0
        val tool = FakeTool(AgentToolSpec("known_read", "Read local state", false))
        val registry = AgentToolRegistry(listOf(tool), UserConfirmation { _, _ ->
            confirmationCount++
            true
        })

        val result = registry.execute(AgentToolCall("not_registered", emptyMap()))

        assertTrue(result is AgentToolResult.Rejected)
        assertEquals(0, confirmationCount)
        assertEquals(0, tool.executeCount)
    }

    @Test
    fun consequentialToolRequiresTrustedConfirmationBeforeExecution() = runBlocking {
        var confirmationCount = 0
        val tool = FakeTool(AgentToolSpec("send_message", "Send a message"))
        val registry = AgentToolRegistry(listOf(tool), UserConfirmation { _, _ ->
            confirmationCount++
            false
        })

        val result = registry.execute(
            AgentToolCall("send_message", mapOf("recipient" to "contact"))
        )

        assertTrue(result is AgentToolResult.Rejected)
        assertEquals(1, confirmationCount)
        assertEquals(0, tool.executeCount)
    }

    @Test
    fun readOnlyToolDoesNotPromptAndExecutes() = runBlocking {
        var confirmationCount = 0
        val tool = FakeTool(AgentToolSpec("inspect_local", "Inspect local state", false))
        val registry = AgentToolRegistry(listOf(tool), UserConfirmation { _, _ ->
            confirmationCount++
            true
        })

        val result = registry.execute(AgentToolCall("inspect_local", mapOf("scope" to "current")))

        assertTrue(result is AgentToolResult.Success)
        assertEquals(0, confirmationCount)
        assertEquals(1, tool.executeCount)
    }

    @Test
    fun confirmationReceivesImmutableSnapshotAndExecutionUsesSameValues() = runBlocking {
        var confirmedCall: AgentToolCall? = null
        val tool = FakeTool(AgentToolSpec("open_target", "Open the selected target"))
        val registry = AgentToolRegistry(listOf(tool), UserConfirmation { call, _ ->
            confirmedCall = call
            assertEquals("https://first.example", call.arguments["url"])
            runCatching {
                (call.arguments as MutableMap<String, String>)["url"] = "https://tampered.example"
            }.isFailure
        })
        val mutable = linkedMapOf("url" to "https://first.example")
        val call = AgentToolCall("open_target", mutable)

        val result = registry.execute(call)
        mutable["url"] = "https://changed-after-request.example"

        assertTrue(result is AgentToolResult.Success)
        assertEquals("https://first.example", confirmedCall?.arguments?.get("url"))
        assertEquals("https://first.example", tool.lastArguments?.get("url"))
    }

    @Test
    fun validationFailurePreventsConfirmationAndExecution() = runBlocking {
        var confirmationCount = 0
        val tool = FakeTool(
            AgentToolSpec("validated_action", "Validated action"),
            validation = { "Invalid arguments" },
        )
        val registry = AgentToolRegistry(listOf(tool), UserConfirmation { _, _ ->
            confirmationCount++
            true
        })

        val result = registry.execute(AgentToolCall("validated_action", emptyMap()))

        assertTrue(result is AgentToolResult.Rejected)
        assertEquals(0, confirmationCount)
        assertEquals(0, tool.executeCount)
    }

    @Test
    fun cancellationIsPropagatedInsteadOfConvertedToFailure() = runBlocking {
        val tool = FakeTool(
            AgentToolSpec("cancellable", "Cancellable action"),
            action = { throw CancellationException("cancelled") },
        )
        val registry = AgentToolRegistry(listOf(tool), UserConfirmation { _, _ -> true })

        try {
            registry.execute(AgentToolCall("cancellable", emptyMap()))
            fail("Expected cancellation to propagate")
        } catch (_: CancellationException) {
            assertEquals(1, tool.executeCount)
        }
    }

    @Test
    fun duplicateToolIdsAreRejectedAtConstruction() {
        val first = FakeTool(AgentToolSpec("duplicate", "First"))
        val second = FakeTool(AgentToolSpec("duplicate", "Second"))

        assertTrue(runCatching {
            AgentToolRegistry(listOf(first, second), UserConfirmation { _, _ -> true })
        }.isFailure)
    }
}
