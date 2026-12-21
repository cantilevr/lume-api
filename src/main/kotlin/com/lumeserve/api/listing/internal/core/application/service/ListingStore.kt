package com.lumeserve.api.listing.internal.core.application.service

import com.lumeserve.api.listing.internal.core.application.port.ListingRepository
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.ListingContent
import com.lumeserve.api.listing.internal.core.domain.ListingEdit
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class ListingStore(
    private val listings: ListingRepository,
    private val clock: Clock,
) {
    @Transactional
    fun create(
        @InAccount account: AccountId,
        content: ListingContent,
        languages: Languages,
    ): Listing {
        val listing =
            Listing.create(ListingId.new(clock), account, content, languages, clock.instant())
        listings.insert(listing)
        return listing
    }

    @Transactional(noRollbackFor = [Invalid::class])
    fun check(
        @InAccount account: AccountId,
        content: ListingContent,
        languages: Languages,
    ) {
        Listing.create(ListingId.new(clock), account, content, languages, clock.instant())
    }

    @Transactional
    fun change(
        @InAccount account: AccountId,
        id: ListingId,
        edit: ListingEdit,
        languages: Languages,
    ): Pair<Listing, Boolean> = changed(find(account, id)) { it.change(edit, languages) }

    @Transactional
    fun changePhoto(
        @InAccount account: AccountId,
        id: ListingId,
        key: FileKey,
    ): Pair<Listing, Boolean> = changed(find(account, id)) { it.changePhoto(key) }

    @Transactional
    fun removePhoto(
        @InAccount account: AccountId,
        id: ListingId,
    ): Pair<Listing, Boolean> = changed(find(account, id)) { it.removePhoto() }

    @Transactional
    fun remove(
        @InAccount account: AccountId,
        id: ListingId,
    ) {
        listings.delete(find(account, id))
    }

    private fun changed(
        listing: Listing,
        change: (Listing) -> Boolean,
    ): Pair<Listing, Boolean> {
        val changed = change(listing)
        if (changed) {
            check(listings.update(listing)) { "${listing.id} moved on while its product held it" }
        }
        return listing to changed
    }

    private fun find(
        account: AccountId,
        id: ListingId,
    ): Listing = listings.find(account, id) ?: throw NotFound(ListingErrors.LISTING_NOT_FOUND)
}
