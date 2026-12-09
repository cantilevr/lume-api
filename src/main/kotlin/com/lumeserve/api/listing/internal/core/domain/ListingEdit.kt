package com.lumeserve.api.listing.internal.core.domain

data class ListingEdit(
    val name: TranslatedText?,
    val description: TranslatedText?,
    val offers: List<EditedOffer>,
)
