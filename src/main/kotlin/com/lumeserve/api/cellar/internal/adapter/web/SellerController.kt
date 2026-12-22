package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.application.query.GetSeller
import com.lumeserve.api.cellar.internal.core.application.query.GetSellerWine
import com.lumeserve.api.cellar.internal.core.application.query.ListSellerWines
import com.lumeserve.api.cellar.internal.core.application.query.ListSellers
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.Malformed
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.platform.web.PageResponse
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.ListingId
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.headers.Header
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import org.springdoc.core.annotations.ParameterObject
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class SellerController(
    private val dispatcher: Dispatcher,
) {
    @GetMapping("/cellar/sellers", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(ListSellers.Query::class)
    @Refuses(PlatformErrors.PAGING_LIMIT_INVALID, PlatformErrors.PAGING_CURSOR_INVALID)
    fun listSellers(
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
    ): PageResponse<String> =
        PageResponse.of(
            dispatcher.ask(ListSellers.Query(PageRequest.of(after, limit, count = false))),
        ) { it }

    @GetMapping("/cellar/sellers/{address}", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(GetSeller.Query::class)
    @Refuses(CellarErrors.SELLER_NOT_FOUND)
    fun getSeller(
        @PathVariable address: String,
    ): SellerResponse = SellerResponse.of(dispatcher.ask(GetSeller.Query(address)))

    @GetMapping("/cellar/sellers/{address}/wines", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(ListSellerWines.Query::class)
    @Refuses(
        CellarErrors.SELLER_NOT_FOUND,
        PlatformErrors.PAGING_LIMIT_INVALID,
        PlatformErrors.PAGING_CURSOR_INVALID,
        CellarErrors.IDS_TOO_MANY,
    )
    @ApiResponse(
        responseCode = "200",
        headers = [
            Header(
                name = HttpHeaders.CONTENT_LANGUAGE,
                description = "The language the wines are in",
                schema = Schema(ref = "#/components/schemas/language"),
            ),
        ],
    )
    fun listSellerWines(
        @PathVariable address: String,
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
        @ParameterObject filters: PublicWineFiltersRequest,
        @RequestHeader(HttpHeaders.ACCEPT_LANGUAGE, required = false) acceptLanguage: String?,
    ): ResponseEntity<PageResponse<PublicWineResponse>> {
        val trimmed = filters.trimmed()
        val ids = trimmed.ids?.let(::idsOf)
        val wines =
            dispatcher.ask(
                ListSellerWines.Query(
                    address,
                    if (ids == null) PageRequest.of(after, limit) else EVERY_ID,
                    trimmed.producer,
                    trimmed.region,
                    trimmed.grape,
                    ids,
                    AcceptedLanguages.of(acceptLanguage),
                ),
            )
        return ResponseEntity
            .ok()
            .header(HttpHeaders.CONTENT_LANGUAGE, wines.language.key)
            .header(HttpHeaders.VARY, HttpHeaders.ACCEPT_LANGUAGE)
            .body(PageResponse.of(wines.value, PublicWineResponse::of))
    }

    @GetMapping(
        "/cellar/sellers/{address}/wines/{wineId}",
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
    @Sends(GetSellerWine.Query::class)
    @Refuses(CellarErrors.SELLER_NOT_FOUND, CellarErrors.WINE_NOT_FOUND)
    @ApiResponse(
        responseCode = "200",
        headers = [
            Header(
                name = HttpHeaders.CONTENT_LANGUAGE,
                description = "The language the wine is in",
                schema = Schema(ref = "#/components/schemas/language"),
            ),
        ],
    )
    fun getSellerWine(
        @PathVariable address: String,
        @PathVariable wineId: UUID,
        @RequestHeader(HttpHeaders.ACCEPT_LANGUAGE, required = false) acceptLanguage: String?,
    ): ResponseEntity<PublicWineResponse> {
        val wine =
            dispatcher.ask(
                GetSellerWine.Query(
                    address,
                    ListingId(wineId),
                    AcceptedLanguages.of(acceptLanguage),
                ),
            )
        return ResponseEntity
            .ok()
            .header(HttpHeaders.CONTENT_LANGUAGE, wine.language.key)
            .header(HttpHeaders.VARY, HttpHeaders.ACCEPT_LANGUAGE)
            .body(PublicWineResponse.of(wine.value))
    }

    private fun idsOf(ids: List<String>): Set<ListingId> {
        val parsed = ids.map(::uuidOf)
        val malformed =
            parsed.withIndex().filter { it.value == null }.map {
                FieldError("ids[${it.index}]", ErrorCode(PlatformErrors.REQUEST_FIELD_MALFORMED))
            }
        if (malformed.isNotEmpty()) {
            throw Malformed(
                PlatformErrors.REQUEST_MALFORMED,
                errors = malformed,
            )
        }
        if (ids.size > MAX_IDS) {
            throw Invalid(
                listOf(
                    FieldError(
                        "ids",
                        ErrorCode(CellarErrors.IDS_TOO_MANY),
                        mapOf("max" to MAX_IDS),
                    ),
                ),
            )
        }
        return parsed.map { ListingId(checkNotNull(it)) }.toSet()
    }

    private fun uuidOf(id: String): UUID? =
        try {
            UUID.fromString(id).takeIf { it.toString() == id.lowercase() }
        } catch (_: IllegalArgumentException) {
            null
        }

    companion object {
        const val MAX_IDS = 50
        private val EVERY_ID = PageRequest(after = null, limit = MAX_IDS, count = false)
    }
}
