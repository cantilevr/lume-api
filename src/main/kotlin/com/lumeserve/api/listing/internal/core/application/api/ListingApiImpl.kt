package com.lumeserve.api.listing.internal.core.application.api

import com.lumeserve.api.listing.ListingApi
import com.lumeserve.api.listing.ListingChange
import com.lumeserve.api.listing.ListingDetails
import com.lumeserve.api.listing.ListingInput
import com.lumeserve.api.listing.NewListing
import com.lumeserve.api.listing.internal.core.application.service.ListingReader
import com.lumeserve.api.listing.internal.core.application.service.ListingStore
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component

@Component
class ListingApiImpl(
    private val store: ListingStore,
    private val reader: ListingReader,
    private val types: FrontDoorTypes,
) : ListingApi {
    override fun create(
        account: AccountId,
        listing: NewListing,
        languages: Languages,
    ): ListingDetails = types.details(store.create(account, types.content(listing), languages))

    override fun change(
        account: AccountId,
        listing: ListingId,
        input: ListingInput,
        languages: Languages,
    ): ListingChange {
        val (changedListing, changed) =
            store.change(account, listing, types.edit(input), languages)
        return ListingChange(types.details(changedListing), changed)
    }

    override fun remove(
        account: AccountId,
        listing: ListingId,
    ) = store.remove(account, listing)

    override fun get(
        account: AccountId,
        listing: ListingId,
    ): ListingDetails = types.details(reader.get(account, listing))

    override fun getAll(
        account: AccountId,
        listings: List<ListingId>,
    ): List<ListingDetails> = reader.getAll(account, listings).map(types::details)
}
