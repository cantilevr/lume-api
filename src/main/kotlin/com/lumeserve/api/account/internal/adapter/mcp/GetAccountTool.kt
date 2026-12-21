package com.lumeserve.api.account.internal.adapter.mcp

import com.lumeserve.api.account.internal.adapter.web.AccountResponse
import com.lumeserve.api.account.internal.core.application.query.GetAccount
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.mcp.NoInput
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import org.springframework.stereotype.Component
import kotlin.reflect.typeOf

@Component
class GetAccountTool(
    private val dispatcher: Dispatcher,
) : ToolDefinition<NoInput>(
        name = NAME,
        title = "Read the account",
        description =
            "Read the lume account you're connected to: its name, its languages (the first is " +
                "its main one, and any text you write, such as a wine's name, may be in these " +
                "only), the products it has on, and the permissions you hold in it. Call it first.",
        input = NoInput::class,
        output = typeOf<AccountResponse>(),
        sends = GetAccount.Query::class,
        hints = ToolHints(readOnly = true),
    ) {
    override fun run(input: NoInput): AccountResponse {
        val account = (CurrentCall.get().actor as AgentActor).account
        return AccountResponse.of(dispatcher.ask(GetAccount.Query(account)))
    }

    companion object {
        const val NAME = "account_get_account"
    }
}
