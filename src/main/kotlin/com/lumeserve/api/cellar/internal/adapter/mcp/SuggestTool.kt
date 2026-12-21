package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.adapter.web.SuggestionsResponse
import com.lumeserve.api.cellar.internal.core.application.query.Suggest
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import org.springframework.stereotype.Component
import kotlin.reflect.typeOf

@Component
class SuggestTool(
    private val dispatcher: Dispatcher,
) : ToolDefinition<SuggestInput>(
        name = "cellar_suggest",
        title = "Suggest producers, regions and grapes",
        description =
            "Suggest the producers, regions or grapes (`field`) the account's wines already " +
                "have, drafts and published, that start with `prefix`, case and accents ignored: " +
                "at most 10, one spelling each. Use them to write a producer, region or grape " +
                "the way the catalogue already spells it, and to filter cellar_list_wines by a " +
                "whole value. A blank prefix answers none.",
        input = SuggestInput::class,
        output = typeOf<SuggestionsResponse>(),
        sends = Suggest.Query::class,
        hints = ToolHints(readOnly = true),
    ) {
    override fun run(input: SuggestInput): SuggestionsResponse {
        val account = (CurrentCall.get().actor as AgentActor).account
        return SuggestionsResponse(
            dispatcher.ask(Suggest.Query(account, input.field, input.prefix)),
        )
    }
}
