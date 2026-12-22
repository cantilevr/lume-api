package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.adapter.web.WineForm
import com.lumeserve.api.cellar.internal.adapter.web.WineResponse
import com.lumeserve.api.cellar.internal.core.application.command.ChangeWine
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component
import kotlin.reflect.typeOf

@Component
class ChangeWineTool(
    private val dispatcher: Dispatcher,
    private val form: WineForm,
) : ToolDefinition<ChangeWineInput>(
        name = "cellar_change_wine",
        title = "Change a wine",
        description =
            "Change a wine of the account's catalogue, by its `wineId`. Send the whole wine " +
                "under `wine`, with the `version` cellar_get_wine answered: an optional field " +
                "left out or empty is cleared. Offers are told apart by `volumeMl` and `units`: " +
                "an offer sent with the size and units of one the wine has keeps it, at the " +
                "price sent, and one left out is removed. An offer given another size or units " +
                "is a new one, so buyers' carts drop the old. A stale version is refused as " +
                "`conflict.stale`: the wine changed since you read it, perhaps by this very " +
                "change, so read it again before changing it again. A change that makes it the " +
                "same as another of the catalogue's wines is refused as " +
                "`cellar.wine.duplicate`, naming that wine in `wine`. A change that would leave " +
                "a published wine incomplete is refused as `cellar.wine.incomplete`, naming " +
                "what's `missing`. Photos and technical sheets are changed in Console. " +
                WINE_TERMS,
        input = ChangeWineInput::class,
        output = typeOf<WineResponse>(),
        sends = ChangeWine.Command::class,
        hints = ToolHints(readOnly = false, idempotent = true),
    ) {
    override fun run(input: ChangeWineInput): WineResponse =
        try {
            change(input)
        } catch (invalid: Invalid) {
            throw underWine(invalid)
        }

    private fun underWine(invalid: Invalid): Invalid =
        Invalid(invalid.errors.map { it.copy(field = "wine.${it.field}") })

    private fun change(input: ChangeWineInput): WineResponse {
        val account = (CurrentCall.get().actor as AgentActor).account
        val fields = Fields()
        val facts = form.facts(fields, input.wine)
        val listing = form.listing(fields, input.wine)
        fields.orThrow()
        return WineResponse.of(
            dispatcher.send(
                ChangeWine.Command(
                    account,
                    ListingId(input.wineId),
                    input.wine.version,
                    facts,
                    listing,
                ),
            ),
        )
    }
}
