package com.lumeserve.api.listing.internal.core.application.api

import com.lumeserve.api.listing.ListingDetails
import com.lumeserve.api.listing.ListingOffer
import com.lumeserve.api.listing.NewListing
import com.lumeserve.api.listing.NewOffer
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.ListingContent
import com.lumeserve.api.listing.internal.core.domain.Offer
import com.lumeserve.api.listing.internal.core.domain.Quantity
import com.lumeserve.api.listing.internal.core.domain.QuantityUnit
import com.lumeserve.api.listing.internal.core.domain.TranslatedText
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.files.FileStore
import com.lumeserve.api.shared.OfferId
import com.lumeserve.api.shared.TextId
import org.springframework.stereotype.Component
import java.time.Clock
import com.lumeserve.api.listing.Quantity as FrontQuantity
import com.lumeserve.api.listing.QuantityUnit as FrontUnit
import com.lumeserve.api.listing.TranslatedText as FrontText

@Component
class FrontDoorTypes(
    private val files: FileStore,
    private val clock: Clock,
) {
    fun content(listing: NewListing): ListingContent {
        val fields = Fields()
        val name = text(fields, "name", listing.name, Listing.NAME_MAX, ListingErrors.NAME_TOO_LONG)
        val description =
            text(
                fields,
                "description",
                listing.description,
                Listing.DESCRIPTION_MAX,
                ListingErrors.DESCRIPTION_TOO_LONG,
            )
        val offers =
            listing.offers.mapIndexedNotNull {
                i,
                offer,
                ->
                offer(fields, "offers[$i]", offer)
            }
        fields.orThrow()
        return ListingContent(name, description, offers)
    }

    fun details(listing: Listing): ListingDetails =
        ListingDetails(
            listing.id,
            front(listing.name, Listing.NAME_MAX, ListingErrors.NAME_TOO_LONG),
            front(listing.description, Listing.DESCRIPTION_MAX, ListingErrors.DESCRIPTION_TOO_LONG),
            listing.photo?.let { files.publicUrl(it).toString() },
            listing.offers.map(::front),
        )

    private fun offer(
        fields: Fields,
        field: String,
        offer: NewOffer,
    ): Offer? {
        val label =
            text(fields, "$field.label", offer.label, Offer.LABEL_MAX, ListingErrors.LABEL_TOO_LONG)
        val quantity =
            offer.quantity?.let {
                fields.field(
                    "$field.quantity",
                ) { Quantity.of(it.amount, QuantityUnit.valueOf(it.unit.name)) }
            }
        return fields.field(field) {
            Offer.of(OfferId.new(clock), label, quantity, offer.units, offer.price)
        }
    }

    private fun text(
        fields: Fields,
        field: String,
        text: FrontText?,
        max: Int,
        tooLong: String,
    ): TranslatedText? =
        text?.let {
            fields.field(field) {
                checkNotNull(TranslatedText.of(TextId.new(clock), it.values, max, tooLong)) {
                    "a front door's text always has a translation"
                }
            }
        }

    private fun front(offer: Offer): ListingOffer =
        ListingOffer(
            offer.id,
            front(offer.label, Offer.LABEL_MAX, ListingErrors.LABEL_TOO_LONG),
            offer.quantity?.let { FrontQuantity.of(it.amount, FrontUnit.valueOf(it.unit.name)) },
            offer.units,
            offer.price,
        )

    private fun front(
        text: TranslatedText?,
        max: Int,
        tooLong: String,
    ): FrontText? = text?.let { FrontText.of(it.values, max, tooLong) }
}
