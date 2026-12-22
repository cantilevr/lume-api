package com.lumeserve.api.cellar.internal.core.application.view

import com.lumeserve.api.cellar.internal.core.application.service.WineListings
import com.lumeserve.api.cellar.internal.core.application.service.WineRecord
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.listing.ListingOffer
import com.lumeserve.api.listing.QuantityUnit
import com.lumeserve.api.listing.TranslatedText
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money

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
                offers = listing.offers.map { OfferView.from(wine.listing, it) },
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
    val volumeMl: Int,
    val units: Int,
    val price: Money,
) {
    companion object {
        fun from(
            wine: ListingId,
            offer: ListingOffer,
        ): OfferView {
            val quantity = checkNotNull(offer.quantity) { "An offer of $wine has no quantity" }
            check(quantity.unit == QuantityUnit.ML) { "An offer of $wine isn't in millilitres" }
            return OfferView(quantity.amount, offer.units, offer.price)
        }
    }
}
