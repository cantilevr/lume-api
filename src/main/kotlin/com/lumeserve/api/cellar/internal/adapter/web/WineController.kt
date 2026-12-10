package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.application.command.AddWine
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.listing.ListingCodes
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.SharedErrors
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class WineController(
    private val dispatcher: Dispatcher,
    private val form: WineForm,
) {
    @PostMapping(
        "/accounts/{accountId}/cellar/wines",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @ResponseStatus(HttpStatus.CREATED)
    @Sends(AddWine.Command::class)
    @Refuses(
        CellarErrors.PRODUCER_TOO_LONG,
        CellarErrors.REGION_TOO_LONG,
        CellarErrors.GRAPE_REQUIRED,
        CellarErrors.GRAPE_TOO_LONG,
        CellarErrors.GRAPES_DUPLICATE,
        CellarErrors.GRAPES_TOO_MANY,
        CellarErrors.VINTAGE_INVALID,
        CellarErrors.ALCOHOL_INVALID,
        ListingCodes.NAME_TOO_LONG,
        ListingCodes.DESCRIPTION_TOO_LONG,
        ListingCodes.LABEL_TOO_LONG,
        ListingCodes.LANGUAGE_UNUSED,
        ListingCodes.OFFERS_TOO_MANY,
        ListingCodes.OFFER_DUPLICATE,
        ListingCodes.OFFER_PRICE_INVALID,
        ListingCodes.OFFER_UNITS_INVALID,
        ListingCodes.QUANTITY_INVALID,
        SharedErrors.LANGUAGE_INVALID,
    )
    fun addWine(
        @PathVariable accountId: UUID,
        @RequestBody request: AddWineRequest,
    ): WineResponse {
        val fields = Fields()
        val facts = form.facts(fields, request)
        val listing = form.listing(fields, request)
        fields.orThrow()
        return WineResponse.of(
            dispatcher.send(AddWine.Command(AccountId(accountId), facts, listing)),
        )
    }
}
