package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.adapter.web.WineResponse
import com.lumeserve.api.cellar.internal.core.application.query.GetWine
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component
import kotlin.reflect.typeOf

@Component
class GetWineTool(
    private val dispatcher: Dispatcher,
) : ToolDefinition<GetWineInput>(
        name = "cellar_get_wine",
        title = "Read a wine",
        description =
            "Read one wine of the account's catalogue, a draft or published, by its `id` as " +
                "cellar_list_wines answers it, with its offers and its `version`. " + WINE_TERMS,
        input = GetWineInput::class,
        output = typeOf<WineResponse>(),
        sends = GetWine.Query::class,
        hints = ToolHints(readOnly = true),
    ) {
    override fun run(input: GetWineInput): WineResponse {
        val account = (CurrentCall.get().actor as AgentActor).account
        return WineResponse.of(dispatcher.ask(GetWine.Query(account, ListingId(input.wineId))))
    }
}
