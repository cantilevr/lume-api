package com.lumeserve.api.cellar.internal.core.application.view

import com.lumeserve.api.cellar.internal.core.application.service.WineListings
import com.lumeserve.api.cellar.internal.core.application.service.WineRecord
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.listing.ListingOffer
import com.lumeserve.api.listing.QuantityUnit
import com.lumeserve.api.listing.TranslatedText
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId

data class WineView(
    val id: ListingId,
    val producer: String?,
    val name: TranslatedText?,
    val region: String?,
    val grapes: List<String>,
    val vintage: Int?,
    val alcohol: Int?,
    val notes: TranslatedText?,
    val offers: List<OfferView>,
    val photoUrl: String?,
    val sheetUrl: String?,
    val status: WineStatus,
    val missing: List<String>,
    val version: Long,
) {
    companion object {
        fun from(
            record: WineRecord,
            sheetUrl: String?,
        ): WineView {
            val (wine, listing, languages) = record
            val facts = wine.facts
            return WineView(
                id = wine.listing,
                producer = facts.producer?.value,
                name = listing.name,
                region = facts.region?.value,
                grapes = facts.grapes.values.map { it.value },
                vintage = facts.vintage?.year,
                alcohol = facts.alcohol?.tenths,
                notes = listing.description,
                offers = listing.offers.map(OfferView::from),
                photoUrl = listing.photoUrl,
                sheetUrl = sheetUrl,
                status = wine.status,
                missing = wine.missing(WineListings.of(listing, languages)),
                version = wine.version,
            )
        }
    }
}

data class OfferView(
    val id: OfferId,
    val label: TranslatedText?,
    val volumeMl: Int,
    val units: Int,
    val price: Money,
) {
    companion object {
        fun from(offer: ListingOffer): OfferView {
            val quantity =
                checkNotNull(offer.quantity) { "A wine's offer ${offer.id} has no quantity" }
            check(
                quantity.unit == QuantityUnit.ML,
            ) { "A wine's offer ${offer.id} isn't in millilitres" }
            return OfferView(offer.id, offer.label, quantity.amount, offer.units, offer.price)
        }
    }
}
