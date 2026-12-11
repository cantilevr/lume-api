package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Grape
import com.lumeserve.api.cellar.internal.core.domain.Grapes
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.listing.ListingCodes
import com.lumeserve.api.listing.ListingInput
import com.lumeserve.api.listing.ListingRules
import com.lumeserve.api.listing.NewListing
import com.lumeserve.api.listing.NewOffer
import com.lumeserve.api.listing.OfferInput
import com.lumeserve.api.listing.Quantity
import com.lumeserve.api.listing.QuantityUnit
import com.lumeserve.api.listing.TranslatedText
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.OfferId
import com.lumeserve.api.shared.SharedErrors
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Year
import java.util.Optional

@Component
class WineForm(
    private val clock: Clock,
) {
    fun facts(
        fields: Fields,
        request: WineFormRequest,
    ): WineFacts {
        val producer = fields.optional("producer") { Producer.of(request.producer) }
        val region = fields.optional("region") { Region.of(request.region) }
        val grapes = grapes(fields, request.grapes)
        val today = Year.now(clock)
        val vintage = request.vintage?.let { fields.field("vintage") { Vintage.of(it, today) } }
        val alcohol = request.alcohol?.let { fields.field("alcohol") { Alcohol.of(it) } }
        return WineFacts(producer, region, grapes, vintage, alcohol)
    }

    private fun grapes(
        fields: Fields,
        grapes: List<String>,
    ): Grapes {
        val passed =
            grapes.mapIndexedNotNull { i, grape -> fields.field("grapes[$i]") { Grape.of(grape) } }
        return fields.field("grapes") { Grapes.of(passed) } ?: Grapes.NONE
    }

    fun listing(
        fields: Fields,
        request: AddWineRequest,
    ): NewListing =
        NewListing(
            name(fields, request),
            notes(fields, request),
            request.offers.mapIndexedNotNull { i, offer -> newOffer(fields, "offers[$i]", offer) },
        )

    fun input(
        fields: Fields,
        request: ChangeWineRequest,
    ): ListingInput =
        ListingInput(
            name(fields, request),
            notes(fields, request),
            request.offers.mapIndexedNotNull {
                i,
                offer,
                ->
                offerInput(fields, "offers[$i]", offer)
            },
        )

    private fun name(
        fields: Fields,
        request: WineFormRequest,
    ): TranslatedText? =
        text(fields, "name", request.name, ListingRules.NAME_MAX, ListingCodes.NAME_TOO_LONG)

    private fun notes(
        fields: Fields,
        request: WineFormRequest,
    ): TranslatedText? =
        text(
            fields,
            "notes",
            request.notes,
            ListingRules.DESCRIPTION_MAX,
            ListingCodes.DESCRIPTION_TOO_LONG,
        )

    private fun newOffer(
        fields: Fields,
        field: String,
        offer: NewOfferRequest,
    ): NewOffer? {
        val label = label(fields, field, offer.label)
        val quantity = volume(fields, field, offer.volumeMl) ?: return null
        return NewOffer(label, quantity, offer.units, offer.price)
    }

    private fun offerInput(
        fields: Fields,
        field: String,
        offer: OfferRequest,
    ): OfferInput? {
        val label = label(fields, field, offer.label)
        val quantity = volume(fields, field, offer.volumeMl) ?: return null
        return OfferInput(offer.id?.let(::OfferId), label, quantity, offer.units, offer.price)
    }

    private fun label(
        fields: Fields,
        field: String,
        label: Map<String, String>?,
    ): TranslatedText? =
        text(fields, "$field.label", label, ListingRules.LABEL_MAX, ListingCodes.LABEL_TOO_LONG)

    private fun volume(
        fields: Fields,
        field: String,
        volumeMl: Int,
    ): Quantity? = fields.field("$field.volumeMl") { Quantity.of(volumeMl, QuantityUnit.ML) }

    private fun text(
        fields: Fields,
        field: String,
        text: Map<String, String>?,
        max: Int,
        tooLong: String,
    ): TranslatedText? {
        if (text == null) return null
        val texts =
            text.entries.mapNotNull { (key, value) ->
                fields.field("$field.$key") { languageOf(key) }?.let { it to value }
            }
        return fields.optional(field) { TranslatedText.of(texts.toMap(), max, tooLong) }
    }

    private fun languageOf(key: String): Language =
        if (key.isBlank()) throw InvalidValue(SharedErrors.LANGUAGE_INVALID) else Language.of(key)

    private fun <T : Any> Fields.optional(
        name: String,
        build: () -> T?,
    ): T? = field(name) { Optional.ofNullable(build()) }?.orElse(null)
}
