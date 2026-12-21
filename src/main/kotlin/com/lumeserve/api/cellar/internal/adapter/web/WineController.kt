package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.application.command.AddWine
import com.lumeserve.api.cellar.internal.core.application.command.ChangeWine
import com.lumeserve.api.cellar.internal.core.application.command.PublishWine
import com.lumeserve.api.cellar.internal.core.application.command.RemoveWine
import com.lumeserve.api.cellar.internal.core.application.command.UnpublishWine
import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField
import com.lumeserve.api.cellar.internal.core.application.query.CountNamedOnlyIn
import com.lumeserve.api.cellar.internal.core.application.query.GetWine
import com.lumeserve.api.cellar.internal.core.application.query.ListWines
import com.lumeserve.api.cellar.internal.core.application.query.Suggest
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.listing.ListingCodes
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.platform.web.PageResponse
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.SharedErrors
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import org.springdoc.core.annotations.ParameterObject
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.WebDataBinder
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.InitBinder
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class WineController(
    private val dispatcher: Dispatcher,
    private val form: WineForm,
) {
    @InitBinder
    fun bindQueryValues(binder: WebDataBinder) {
        binder.registerCustomEditor(SuggestionField::class.java, SuggestionFieldEditor())
        binder.registerCustomEditor(Language::class.java, LanguageEditor())
    }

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
        CellarErrors.WINE_DUPLICATE,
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

    @PutMapping(
        "/accounts/{accountId}/cellar/wines/{wineId}",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(ChangeWine.Command::class)
    @Refuses(
        CellarErrors.PRODUCER_TOO_LONG,
        CellarErrors.REGION_TOO_LONG,
        CellarErrors.GRAPE_REQUIRED,
        CellarErrors.GRAPE_TOO_LONG,
        CellarErrors.GRAPES_DUPLICATE,
        CellarErrors.GRAPES_TOO_MANY,
        CellarErrors.VINTAGE_INVALID,
        CellarErrors.ALCOHOL_INVALID,
        CellarErrors.WINE_INCOMPLETE,
        CellarErrors.WINE_DUPLICATE,
        CellarErrors.WINE_NOT_FOUND,
        ListingCodes.NAME_TOO_LONG,
        ListingCodes.DESCRIPTION_TOO_LONG,
        ListingCodes.LABEL_TOO_LONG,
        ListingCodes.LANGUAGE_UNUSED,
        ListingCodes.OFFERS_TOO_MANY,
        ListingCodes.OFFER_NOT_FOUND,
        ListingCodes.OFFER_REPEATED,
        ListingCodes.OFFER_DUPLICATE,
        ListingCodes.OFFER_PRICE_INVALID,
        ListingCodes.OFFER_UNITS_INVALID,
        ListingCodes.QUANTITY_INVALID,
        SharedErrors.LANGUAGE_INVALID,
        PlatformErrors.CONFLICT_STALE,
    )
    fun changeWine(
        @PathVariable accountId: UUID,
        @PathVariable wineId: UUID,
        @RequestBody request: ChangeWineRequest,
    ): WineResponse {
        val fields = Fields()
        val facts = form.facts(fields, request)
        val listing = form.input(fields, request)
        fields.orThrow()
        return WineResponse.of(
            dispatcher.send(
                ChangeWine.Command(
                    AccountId(accountId),
                    ListingId(wineId),
                    request.version,
                    facts,
                    listing,
                ),
            ),
        )
    }

    @DeleteMapping("/accounts/{accountId}/cellar/wines/{wineId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Sends(RemoveWine.Command::class)
    @Refuses(CellarErrors.WINE_NOT_FOUND, PlatformErrors.CONFLICT_STALE)
    fun removeWine(
        @PathVariable accountId: UUID,
        @PathVariable wineId: UUID,
        @RequestParam version: Long,
    ) = dispatcher.send(RemoveWine.Command(AccountId(accountId), ListingId(wineId), version))

    @PutMapping(
        "/accounts/{accountId}/cellar/wines/{wineId}/published",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(PublishWine.Command::class)
    @Refuses(
        CellarErrors.WINE_INCOMPLETE,
        CellarErrors.WINE_NOT_FOUND,
        PlatformErrors.CONFLICT_STALE,
    )
    fun publishWine(
        @PathVariable accountId: UUID,
        @PathVariable wineId: UUID,
        @RequestBody request: VersionRequest,
    ): WineResponse =
        WineResponse.of(
            dispatcher.send(
                PublishWine.Command(AccountId(accountId), ListingId(wineId), request.version),
            ),
        )

    @DeleteMapping(
        "/accounts/{accountId}/cellar/wines/{wineId}/published",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(UnpublishWine.Command::class)
    @Refuses(CellarErrors.WINE_NOT_FOUND, PlatformErrors.CONFLICT_STALE)
    fun unpublishWine(
        @PathVariable accountId: UUID,
        @PathVariable wineId: UUID,
        @RequestParam version: Long,
    ): WineResponse =
        WineResponse.of(
            dispatcher.send(
                UnpublishWine.Command(AccountId(accountId), ListingId(wineId), version),
            ),
        )

    @GetMapping(
        "/accounts/{accountId}/cellar/wines",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(ListWines.Query::class)
    @Refuses(PlatformErrors.PAGING_LIMIT_INVALID, PlatformErrors.PAGING_CURSOR_INVALID)
    fun listWines(
        @PathVariable accountId: UUID,
        @RequestParam(required = false) after: String?,
        @Parameter(
            schema =
                Schema(
                    type = "integer",
                    format = "int32",
                    minimum = PageRequest.MIN_LIMIT.toString(),
                    maximum = PageRequest.MAX_LIMIT.toString(),
                    defaultValue = PageRequest.DEFAULT_LIMIT.toString(),
                ),
        )
        @RequestParam(required = false)
        limit: Int?,
        @RequestParam(required = false, defaultValue = "false") count: Boolean,
        @ParameterObject filters: WineFiltersRequest,
    ): PageResponse<WineResponse> =
        PageResponse.of(
            dispatcher.ask(
                ListWines.Query(
                    AccountId(accountId),
                    PageRequest.of(after, limit, count),
                    filters.query(),
                ),
            ),
            WineResponse::of,
        )

    @GetMapping(
        "/accounts/{accountId}/cellar/wines/{wineId}",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(GetWine.Query::class)
    @Refuses(CellarErrors.WINE_NOT_FOUND)
    fun getWine(
        @PathVariable accountId: UUID,
        @PathVariable wineId: UUID,
    ): WineResponse =
        WineResponse.of(dispatcher.ask(GetWine.Query(AccountId(accountId), ListingId(wineId))))

    @GetMapping(
        "/accounts/{accountId}/cellar/suggestions",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(Suggest.Query::class)
    fun suggest(
        @PathVariable accountId: UUID,
        @Parameter(
            schema = Schema(type = "string", allowableValues = ["producer", "region", "grape"]),
        )
        @RequestParam
        field: SuggestionField,
        @RequestParam prefix: String,
    ): SuggestionsResponse =
        SuggestionsResponse(dispatcher.ask(Suggest.Query(AccountId(accountId), field, prefix)))

    @GetMapping(
        "/accounts/{accountId}/cellar/named-only-in",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(CountNamedOnlyIn.Query::class)
    fun countNamedOnlyIn(
        @PathVariable accountId: UUID,
        @Parameter(schema = Schema(ref = "#/components/schemas/language"))
        @RequestParam
        language: Language,
    ): NamedOnlyInResponse =
        NamedOnlyInResponse(
            dispatcher.ask(CountNamedOnlyIn.Query(AccountId(accountId), language)),
        )
}
