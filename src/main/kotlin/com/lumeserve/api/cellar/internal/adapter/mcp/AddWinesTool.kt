package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.adapter.web.WineForm
import com.lumeserve.api.cellar.internal.core.application.command.AddWines
import com.lumeserve.api.cellar.internal.core.application.command.RefusedWine
import com.lumeserve.api.cellar.internal.core.application.service.NewWine
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.mcp.ToolDefinition
import com.lumeserve.api.platform.mcp.ToolHints
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import org.springframework.stereotype.Component
import kotlin.reflect.typeOf

@Component
class AddWinesTool(
    private val dispatcher: Dispatcher,
    private val form: WineForm,
) : ToolDefinition<AddWinesInput>(
        name = "cellar_add_wines",
        title = "Add wines",
        description =
            "Add 1 to 50 wines to the account's catalogue in one call, each as " +
                "cellar_add_wine adds one. Each wine is checked on its own: `results` answers " +
                "one per wine, in the order sent, with its `index` and either the `wine` added " +
                "or the `problem` that refused it, so a wine refused never stops the others; " +
                "only a wine that can't be read (a required field missing, a value of the " +
                "wrong type, or a field the schema doesn't have) refuses the whole call, " +
                "adding none. A wine the catalogue already has, the same producer, vintage and " +
                "a name alike, is refused as `cellar.wine.duplicate`, naming it in `wine`: it's " +
                "already there, so don't add it again; one the same as a wine earlier in the " +
                "call is refused the same way, naming that wine's `index`. After a call that " +
                "failed or timed out, look for the wines with cellar_list_wines before adding " +
                "them again. Photos and technical sheets are added in Console. " + WINE_TERMS,
        input = AddWinesInput::class,
        output = typeOf<AddWinesResponse>(),
        sends = AddWines.Command::class,
        hints = ToolHints(readOnly = false),
    ) {
    override fun run(input: AddWinesInput): AddWinesResponse {
        val account = (CurrentCall.get().actor as AgentActor).account
        val wines = mutableListOf<NewWine>()
        val refused = mutableListOf<RefusedWine>()
        input.wines.forEachIndexed { index, wine ->
            val fields = Fields()
            val facts = form.facts(fields, wine)
            val listing = form.listing(fields, wine)
            try {
                fields.orThrow()
                wines += NewWine(index, facts, listing)
            } catch (invalid: Invalid) {
                refused += RefusedWine(index, invalid)
            }
        }
        return AddWinesResponse.of(dispatcher.send(AddWines.Command(account, wines, refused)))
    }
}
