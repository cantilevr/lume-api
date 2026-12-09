package com.lumeserve.api.listing

import com.lumeserve.api.shared.Money

data class NewListing(
    val name: TranslatedText?,
    val description: TranslatedText?,
    val offers: List<NewOffer>,
)

data class NewOffer(
    val label: TranslatedText?,
    val quantity: Quantity?,
    val units: Int,
    val price: Money,
)
