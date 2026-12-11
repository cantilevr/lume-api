package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.cellar.internal.core.domain.WineListing
import com.lumeserve.api.cellar.internal.core.domain.WineOffer
import com.lumeserve.api.listing.ListingDetails
import com.lumeserve.api.listing.ListingInput
import com.lumeserve.api.listing.NewListing
import com.lumeserve.api.listing.TranslatedText
import com.lumeserve.api.shared.Languages

object WineListings {
    fun of(
        listing: ListingDetails,
        languages: Languages,
    ): WineListing =
        WineListing(
            named(listing.name, languages),
            listing.offers.map { WineOffer(it.quantity, it.units) },
        )

    fun of(
        listing: NewListing,
        languages: Languages,
    ): WineListing =
        WineListing(
            named(listing.name, languages),
            listing.offers.map { WineOffer(it.quantity, it.units) },
        )

    fun of(
        listing: ListingInput,
        languages: Languages,
    ): WineListing =
        WineListing(
            named(listing.name, languages),
            listing.offers.map { WineOffer(it.quantity, it.units) },
        )

    private fun named(
        name: TranslatedText?,
        languages: Languages,
    ): Boolean =
        name
            ?.values
            ?.keys
            .orEmpty()
            .any(languages::has)
}
