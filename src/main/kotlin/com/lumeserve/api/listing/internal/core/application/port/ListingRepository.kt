package com.lumeserve.api.listing.internal.core.application.port

import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.shared.ListingId

interface ListingRepository {
    fun find(id: ListingId): Listing?

    fun findAll(ids: List<ListingId>): List<Listing>

    fun insert(listing: Listing)
}
