package com.lumeserve.api.listing.internal.core.application.service

import com.lumeserve.api.listing.internal.core.application.port.ListingRepository
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ListingReader(
    private val listings: ListingRepository,
) {
    @Transactional(readOnly = true)
    fun get(
        @InAccount account: AccountId,
        id: ListingId,
    ): Listing = listings.find(account, id) ?: throw NotFound(ListingErrors.LISTING_NOT_FOUND)

    @Transactional(readOnly = true)
    fun getAll(
        @InAccount account: AccountId,
        ids: List<ListingId>,
    ): List<Listing> {
        val found = listings.findAll(account, ids)
        check(found.size == ids.size) {
            "$account has no listing for ${ids - found.map { it.id }.toSet()}"
        }
        return found
    }

    @Transactional(readOnly = true)
    fun nameOnlyIn(
        @InAccount account: AccountId,
        languages: Languages,
    ): List<ListingId> = listings.nameOnlyIn(account, languages)

    @Transactional(readOnly = true)
    fun photosInUse(
        @InAccount account: AccountId,
    ): Set<FileKey> = listings.photoKeys(account)
}
