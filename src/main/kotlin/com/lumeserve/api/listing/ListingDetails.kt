package com.lumeserve.api.listing

import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Money

data class ListingDetails(
    val id: ListingId,
    val name: TranslatedText?,
    val description: TranslatedText?,
    val photoUrl: String?,
    val offers: List<ListingOffer>,
)

data class ListingOffer(
    val quantity: Quantity?,
    val units: Int,
    val price: Money,
)
