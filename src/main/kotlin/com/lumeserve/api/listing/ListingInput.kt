package com.lumeserve.api.listing

import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId

data class ListingInput(
    val name: TranslatedText?,
    val description: TranslatedText?,
    val offers: List<OfferInput>,
)

data class OfferInput(
    val id: OfferId?,
    val label: TranslatedText?,
    val quantity: Quantity?,
    val units: Int,
    val price: Money,
)
