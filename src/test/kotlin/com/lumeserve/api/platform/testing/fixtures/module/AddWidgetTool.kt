package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Money
import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.boot.test.context.TestComponent
import kotlin.reflect.typeOf

@TestComponent
class AddWidgetTool(
    private val dispatcher: Dispatcher,
) : ToolDefinition<WidgetInput>(
        name = NAME,
        title = "Add a widget",
        description = "Adds a widget, labelled.",
        input = WidgetInput::class,
        output = typeOf<CallSeen>(),
        sends = TestCommand::class,
        hints = ToolHints(readOnly = false),
    ) {
    override fun run(input: WidgetInput): CallSeen =
        CallSeen.of(dispatcher.send(TestCommand(agentsAccount())))

    companion object {
        const val NAME = "account_add_widget"
    }
}

data class WidgetInput(
    val label: String,
    val count: Int = 1,
    val price: Money? = null,
    @field:Schema(ref = "#/components/schemas/languages")
    val languages: List<Language>? = null,
)
