package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.mcp.NoInput
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import org.springframework.boot.test.context.TestComponent
import kotlin.reflect.typeOf

@TestComponent
class AddTestWineTool(
    private val dispatcher: Dispatcher,
) : ToolDefinition<NoInput>(
        name = "cellar_add_test_wine",
        title = "Add a test wine",
        description = "Adds a test wine.",
        input = NoInput::class,
        output = typeOf<CallSeen>(),
        sends = TestProductCommand::class,
        hints = ToolHints(readOnly = false),
    ) {
    override fun run(input: NoInput): CallSeen =
        CallSeen.of(dispatcher.send(TestProductCommand(agentsAccount())))
}
