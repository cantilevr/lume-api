package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.mcp.NoInput
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import org.springframework.boot.test.context.TestComponent
import java.time.Duration
import kotlin.reflect.typeOf

@TestComponent
class WaitWidgetTool :
    ToolDefinition<NoInput>(
        name = NAME,
        title = "Wait for a widget",
        description = "Always asks to try later.",
        input = NoInput::class,
        output = typeOf<CallSeen>(),
        sends = TestCommand::class,
        hints = ToolHints(readOnly = false),
    ) {
    override fun run(input: NoInput): CallSeen =
        throw TryLater(PlatformErrors.REQUEST_TOO_MANY, Duration.ofMillis(1_500))

    companion object {
        const val NAME = "account_wait_widget"
    }
}
