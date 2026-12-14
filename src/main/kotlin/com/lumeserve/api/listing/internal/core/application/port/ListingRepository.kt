package com.lumeserve.api.listing.internal.core.application.port

import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId

interface ListingRepository {
    fun find(
        account: AccountId,
        id: ListingId,
    ): Listing?

    fun findAll(
        account: AccountId,
        ids: List<ListingId>,
    ): List<Listing>

    fun insert(listing: Listing)

    fun update(listing: Listing): Boolean

    fun delete(listing: Listing)

    fun photoKeys(account: AccountId): Set<FileKey>

    fun nameOnlyIn(
        account: AccountId,
        languages: Languages,
    ): List<ListingId>
}
