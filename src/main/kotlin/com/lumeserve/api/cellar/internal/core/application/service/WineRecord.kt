package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.listing.ListingDetails

data class WineRecord(
    val wine: Wine,
    val listing: ListingDetails,
)
