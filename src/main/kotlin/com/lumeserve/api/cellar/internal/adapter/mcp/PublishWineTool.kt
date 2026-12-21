package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.adapter.web.WineResponse
import com.lumeserve.api.cellar.internal.core.application.command.PublishWine
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component
import kotlin.reflect.typeOf

@Component
class PublishWineTool(
    private val dispatcher: Dispatcher,
) : ToolDefinition<WineVersionInput>(
        name = "cellar_publish_wine",
        title = "Publish a wine",
        description =
            "Publish a draft wine of the account's catalogue, by its `wineId`, with the " +
                "`version` cellar_get_wine answered, so buyers see it on the seller's shared " +
                "link. A wine missing what publishing needs is refused as " +
                "`cellar.wine.incomplete`, naming what's `missing`. Publishing a published " +
                "wine changes nothing. A stale version is refused as `conflict.stale`: the wine " +
                "changed since you read it, perhaps by this very call, so read it again before " +
                "publishing it again. Photos and technical sheets are added in Console.",
        input = WineVersionInput::class,
        output = typeOf<WineResponse>(),
        sends = PublishWine.Command::class,
        hints = ToolHints(readOnly = false, idempotent = true),
    ) {
    override fun run(input: WineVersionInput): WineResponse {
        val account = (CurrentCall.get().actor as AgentActor).account
        return WineResponse.of(
            dispatcher.send(PublishWine.Command(account, ListingId(input.wineId), input.version)),
        )
    }
}
