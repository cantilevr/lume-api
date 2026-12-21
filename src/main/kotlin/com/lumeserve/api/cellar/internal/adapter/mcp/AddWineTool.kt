package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.adapter.web.AddWineRequest
import com.lumeserve.api.cellar.internal.adapter.web.WineForm
import com.lumeserve.api.cellar.internal.adapter.web.WineResponse
import com.lumeserve.api.cellar.internal.core.application.command.AddWine
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import org.springframework.stereotype.Component
import kotlin.reflect.typeOf

@Component
class AddWineTool(
    private val dispatcher: Dispatcher,
    private val form: WineForm,
) : ToolDefinition<AddWineRequest>(
        name = "cellar_add_wine",
        title = "Add a wine",
        description =
            "Add a wine to the account's catalogue, as a draft; anything left out is listed in " +
                "`missing` until it's filled in. A wine the catalogue already has, the same " +
                "producer, vintage and a name alike, is refused as `cellar.wine.duplicate`, " +
                "naming it in `wine`: it's already there, so don't add it again. After a call " +
                "that failed or timed out, look for the wine with cellar_list_wines before " +
                "adding it again. Photos and technical sheets are added in Console. " + WINE_TERMS,
        input = AddWineRequest::class,
        output = typeOf<WineResponse>(),
        sends = AddWine.Command::class,
        hints = ToolHints(readOnly = false),
    ) {
    override fun run(input: AddWineRequest): WineResponse {
        val account = (CurrentCall.get().actor as AgentActor).account
        val fields = Fields()
        val facts = form.facts(fields, input)
        val listing = form.listing(fields, input)
        fields.orThrow()
        return WineResponse.of(dispatcher.send(AddWine.Command(account, facts, listing)))
    }
}
