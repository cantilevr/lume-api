package com.lumeserve.api.listing

import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileRules
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId

interface ListingApi {
    fun create(
        account: AccountId,
        listing: NewListing,
        languages: Languages,
    ): ListingDetails

    fun check(
        account: AccountId,
        listing: NewListing,
        languages: Languages,
    )

    fun change(
        account: AccountId,
        listing: ListingId,
        content: NewListing,
        languages: Languages,
    ): ListingChange

    fun changePhoto(
        account: AccountId,
        listing: ListingId,
        key: FileKey,
    ): ListingChange

    fun removePhoto(
        account: AccountId,
        listing: ListingId,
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

    fun nameOnlyIn(
        account: AccountId,
        languages: Languages,
    ): List<ListingId>

    val photoRules: FileRules
}
