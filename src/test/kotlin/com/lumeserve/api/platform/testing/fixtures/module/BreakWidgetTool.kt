package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.mcp.NoInput
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import org.springframework.boot.test.context.TestComponent
import kotlin.reflect.typeOf

@TestComponent
class BreakWidgetTool :
    ToolDefinition<NoInput>(
        name = NAME,
        title = "Break a widget",
        description = "Always fails.",
        input = NoInput::class,
        output = typeOf<CallSeen>(),
        sends = TestCommand::class,
        hints = ToolHints(readOnly = false, destructive = true),
    ) {
    override fun run(input: NoInput): CallSeen = error("the tool broke")

    companion object {
        const val NAME = "account_break_widget"
    }
}
