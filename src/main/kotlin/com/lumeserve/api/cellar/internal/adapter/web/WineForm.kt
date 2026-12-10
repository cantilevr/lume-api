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
        val grapes =
            request.grapes.mapIndexedNotNull { i, grape ->
                fields.field("grapes[$i]") { Grape.of(grape) }
            }
        return WineFacts(
            producer = fields.optional("producer") { Producer.of(request.producer) },
            region = fields.optional("region") { Region.of(request.region) },
            grapes = fields.field("grapes") { Grapes.of(grapes) } ?: Grapes.NONE,
            vintage =
                request.vintage?.let {
                    fields.field(
                        "vintage",
                    ) { Vintage.of(it, Year.now(clock)) }
                },
            alcohol = request.alcohol?.let { fields.field("alcohol") { Alcohol.of(it) } },
        )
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
    ): TranslatedText? =
        text
            ?.let { languagesOf(fields, field, it) }
            ?.let { texts -> fields.optional(field) { TranslatedText.of(texts, max, tooLong) } }

    private fun languagesOf(
        fields: Fields,
        field: String,
        text: Map<String, String>,
    ): Map<Language, String>? {
        val texts =
            text.entries.mapNotNull { (key, value) ->
                fields.field("$field.$key") { languageOf(key) }?.let { it to value }
            }
        return texts.toMap().takeIf { texts.size == text.size }
    }

    private fun languageOf(key: String): Language =
        if (key.isBlank()) throw InvalidValue(SharedErrors.LANGUAGE_INVALID) else Language.of(key)

    private fun <T : Any> Fields.optional(
        name: String,
        build: () -> T?,
    ): T? = field(name) { Optional.ofNullable(build()) }?.orElse(null)
}
