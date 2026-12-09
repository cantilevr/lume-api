package com.lumeserve.api.listing

data class ListingChange(
    val listing: ListingDetails,
    val changed: Boolean,
)
