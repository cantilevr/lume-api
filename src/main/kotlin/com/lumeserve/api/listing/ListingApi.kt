package com.lumeserve.api.listing

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId

interface ListingApi {
    fun create(
        account: AccountId,
        listing: NewListing,
        languages: Languages,
    ): ListingDetails

    fun change(
        account: AccountId,
        listing: ListingId,
        input: ListingInput,
        languages: Languages,
    ): ListingChange

    fun remove(
        account: AccountId,
        listing: ListingId,
    )

    fun get(
        account: AccountId,
        listing: ListingId,
    ): ListingDetails

    fun getAll(
        account: AccountId,
        listings: List<ListingId>,
    ): List<ListingDetails>
}
