package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.cellar.events.WineAdded
import com.lumeserve.api.cellar.internal.core.application.port.WineRepository
import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineOffers
import com.lumeserve.api.listing.ListingApi
import com.lumeserve.api.listing.NewListing
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.event.EventPublisher
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class WineStore(
    private val wines: WineRepository,
    private val listings: ListingApi,
    private val accounts: AccountApi,
    private val events: EventPublisher,
    private val clock: Clock,
) {
    @Transactional
    fun add(
        @InAccount account: AccountId,
        facts: WineFacts,
        listing: NewListing,
    ): WineRecord {
        val languages = accounts.get(account).languages
        WineOffers.check(WineListings.of(listing, languages).offers)
        val created = listings.create(account, listing, languages)
        val wine = Wine.add(created.id, account, facts, clock.instant())
        wines.insert(wine)
        events.publish(WineAdded(events.header(), wine.listing))
        return WineRecord(wine, created, languages)
    }
}
