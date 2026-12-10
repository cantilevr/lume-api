package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Grape
import com.lumeserve.api.cellar.internal.core.domain.Grapes
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.listing.ListingCodes
import com.lumeserve.api.listing.ListingRules
import com.lumeserve.api.listing.NewListing
import com.lumeserve.api.listing.NewOffer
import com.lumeserve.api.listing.Quantity
import com.lumeserve.api.listing.QuantityUnit
import com.lumeserve.api.listing.TranslatedText
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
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
        request: AddWineRequest,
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
            name =
                text(
                    fields,
                    "name",
                    request.name,
                    ListingRules.NAME_MAX,
                    ListingCodes.NAME_TOO_LONG,
                ),
            description =
                text(
                    fields,
                    "notes",
                    request.notes,
                    ListingRules.DESCRIPTION_MAX,
                    ListingCodes.DESCRIPTION_TOO_LONG,
                ),
            offers =
                request.offers.mapIndexedNotNull {
                    i,
                    offer,
                    ->
                    offer(fields, "offers[$i]", offer)
                },
        )

    private fun offer(
        fields: Fields,
        field: String,
        offer: NewOfferRequest,
    ): NewOffer? {
        val label =
            text(
                fields,
                "$field.label",
                offer.label,
                ListingRules.LABEL_MAX,
                ListingCodes.LABEL_TOO_LONG,
            )
        val quantity =
            fields.field("$field.volumeMl") { Quantity.of(offer.volumeMl, QuantityUnit.ML) }
                ?: return null
        return NewOffer(label, quantity, offer.units, offer.price)
    }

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
