package com.lumeserve.api.listing.internal.core.application.service

import com.lumeserve.api.listing.internal.core.application.port.ListingRepository
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.ListingContent
import com.lumeserve.api.platform.command.InAccount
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
}
