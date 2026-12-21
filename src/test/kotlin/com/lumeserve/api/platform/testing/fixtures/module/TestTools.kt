package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.mcp.NoInput
import com.lumeserve.api.platform.mcp.ToolDeclarations
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Money
import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.boot.test.context.TestComponent
import java.time.Duration
import kotlin.reflect.typeOf

@TestComponent
class TestTools(
    dispatcher: Dispatcher,
) : ToolDeclarations {
    override val tools =
        listOf(
            ToolDefinition(
                name = ADD_WIDGET,
                title = "Add a widget",
                description = "Adds a widget, labelled.",
                input = WidgetInput::class,
                output = typeOf<CallSeen>(),
                sends = TestCommand::class,
                hints = ToolHints(readOnly = false),
            ) { _ -> CallSeen.of(dispatcher.send(TestCommand(account()))) },
            ToolDefinition(
                name = ADD_WINE,
                title = "Add a wine",
                description = "Adds a wine.",
                input = NoInput::class,
                output = typeOf<CallSeen>(),
                sends = TestProductCommand::class,
                hints = ToolHints(readOnly = false),
            ) { _ -> CallSeen.of(dispatcher.send(TestProductCommand(account()))) },
            ToolDefinition(
                name = BREAK_WIDGET,
                title = "Break a widget",
                description = "Always fails.",
                input = NoInput::class,
                output = typeOf<CallSeen>(),
                sends = TestCommand::class,
                hints = ToolHints(readOnly = false, destructive = true),
            ) { _ -> error("the tool broke") },
            ToolDefinition(
                name = WAIT_WIDGET,
                title = "Wait for a widget",
                description = "Always asks to try later.",
                input = NoInput::class,
                output = typeOf<CallSeen>(),
                sends = TestCommand::class,
                hints = ToolHints(readOnly = false),
            ) { _ -> throw TryLater(PlatformErrors.REQUEST_TOO_MANY, Duration.ofMillis(1_500)) },
        )

    private fun account(): AccountId = (CurrentCall.get().actor as AgentActor).account

    companion object {
        const val ADD_WIDGET = "account_add_widget"
        const val ADD_WINE = "cellar_add_wine"
        const val BREAK_WIDGET = "account_break_widget"
        const val WAIT_WIDGET = "account_wait_widget"
    }
}

data class WidgetInput(
    val label: String,
    val count: Int = 1,
    val price: Money? = null,
    @field:Schema(ref = "#/components/schemas/languages")
    val languages: List<Language>? = null,
)
