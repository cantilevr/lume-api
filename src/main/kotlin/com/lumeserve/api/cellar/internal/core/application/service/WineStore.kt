package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.cellar.events.WineAdded
import com.lumeserve.api.cellar.events.WineChanged
import com.lumeserve.api.cellar.events.WinePublished
import com.lumeserve.api.cellar.events.WineRemoved
import com.lumeserve.api.cellar.events.WineUnpublished
import com.lumeserve.api.cellar.internal.core.application.port.WineRepository
import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineIdentity
import com.lumeserve.api.cellar.internal.core.domain.WineOffers
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.listing.ListingApi
import com.lumeserve.api.listing.ListingChange
import com.lumeserve.api.listing.ListingInput
import com.lumeserve.api.listing.NewListing
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.event.EventPublisher
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class WineStore(
    private val wines: WineRepository,
    private val listings: ListingApi,
    private val accounts: AccountApi,
    private val events: EventPublisher,
    private val same: SameWines,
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
        same.lock(account)
        same.check(account, facts, listing.name, except = null)
        return insert(account, facts, listing, languages)
    }

    @Transactional
    fun addAll(
        @InAccount account: AccountId,
        wines: List<NewWine>,
    ): List<AddOutcome> {
        val languages = accounts.get(account).languages
        same.lock(account)
        val passed = mutableListOf<NewWine>()
        val refused =
            wines.mapNotNull { wine ->
                try {
                    checkNew(account, wine, passed, languages)
                    passed += wine
                    null
                } catch (refusal: Refusal) {
                    NotAdded(wine.index, refusal)
                }
            }
        val added =
            passed.map { wine ->
                try {
                    Added(wine.index, insert(account, wine.facts, wine.listing, languages))
                } catch (refusal: Refusal) {
                    throw IllegalStateException("wine ${wine.index} passed its checks", refusal)
                }
            }
        return (added + refused).sortedBy { it.index }
    }

    @Transactional
    fun change(
        @InAccount account: AccountId,
        id: ListingId,
        version: Long,
        facts: WineFacts,
        listing: ListingInput,
    ): WineRecord {
        val wine = lockAt(account, id, version)
        val languages = accounts.get(account).languages
        val incoming = WineListings.of(listing, languages)
        WineOffers.check(incoming.offers)
        val factsChanged = wine.changeFacts(facts, incoming)
        same.lock(account)
        same.check(account, facts, listing.name, except = id)
        val (details, listingChanged) = listings.change(account, id, listing, languages)
        if (!factsChanged && !listingChanged) return WineRecord(wine, details, languages)
        val updated = checkNotNull(wines.update(wine)) { "$id moved on while it was locked" }
        events.publish(WineChanged(events.header(), id))
        return WineRecord(updated, details, languages)
    }

    @Transactional
    fun publish(
        @InAccount account: AccountId,
        id: ListingId,
        version: Long,
    ): WineRecord {
        val wine = lockAt(account, id, version)
        val languages = accounts.get(account).languages
        val details = listings.get(account, id)
        if (!wine.publish(WineListings.of(details, languages))) {
            return WineRecord(wine, details, languages)
        }
        val updated = checkNotNull(wines.update(wine)) { "$id moved on while it was locked" }
        events.publish(WinePublished(events.header(), id))
        return WineRecord(updated, details, languages)
    }

    @Transactional
    fun unpublish(
        @InAccount account: AccountId,
        id: ListingId,
        version: Long,
    ): WineRecord {
        val wine = lockAt(account, id, version)
        val languages = accounts.get(account).languages
        val details = listings.get(account, id)
        if (!wine.unpublish()) return WineRecord(wine, details, languages)
        val updated = checkNotNull(wines.update(wine)) { "$id moved on while it was locked" }
        events.publish(WineUnpublished(events.header(), id))
        return WineRecord(updated, details, languages)
    }

    @Transactional
    fun unpublishUnnamed(
        @InAccount account: AccountId,
        removed: List<Language>,
    ): Int =
        listings.nameOnlyIn(account, Languages.of(removed)).count { id ->
            val wine = checkNotNull(wines.lock(account, id)) { "$id is a listing with no wine" }
            if (!wine.unpublish()) return@count false
            checkNotNull(wines.update(wine)) { "$id moved on while it was locked" }
            events.publish(WineUnpublished(events.header(), id))
            true
        }

    @Transactional
    fun changePhoto(
        @InAccount account: AccountId,
        id: ListingId,
        version: Long,
        key: FileKey,
    ): WineRecord {
        val wine = lockAt(account, id, version)
        return changedListing(wine, listings.changePhoto(account, id, key))
    }

    @Transactional
    fun removePhoto(
        @InAccount account: AccountId,
        id: ListingId,
        version: Long,
    ): WineRecord {
        val wine = lockAt(account, id, version)
        return changedListing(wine, listings.removePhoto(account, id))
    }

    @Transactional
    fun changeSheet(
        @InAccount account: AccountId,
        id: ListingId,
        version: Long,
        key: FileKey,
    ): WineRecord {
        val wine = lockAt(account, id, version)
        return changedWine(wine, wine.changeSheet(key))
    }

    @Transactional
    fun removeSheet(
        @InAccount account: AccountId,
        id: ListingId,
        version: Long,
    ): WineRecord {
        val wine = lockAt(account, id, version)
        return changedWine(wine, wine.removeSheet())
    }

    @Transactional
    fun remove(
        @InAccount account: AccountId,
        id: ListingId,
        version: Long,
    ) {
        lockAt(account, id, version)
        check(wines.delete(account, id, version)) { "$id moved on while it was locked" }
        listings.remove(account, id)
        events.publish(WineRemoved(events.header(), id))
    }

    private fun checkNew(
        account: AccountId,
        wine: NewWine,
        before: List<NewWine>,
        languages: Languages,
    ) {
        WineOffers.check(WineListings.of(wine.listing, languages).offers)
        listings.check(account, wine.listing, languages)
        if (same.grapesAlike(account, wine.facts.grapes)) {
            throw Refused(CellarErrors.GRAPES_DUPLICATE)
        }
        same.check(account, wine.facts, wine.listing.name, except = null)
        val identity = identityOf(wine) ?: return
        val twin = before.firstOrNull { identityOf(it)?.sameAs(identity) == true }
        if (twin != null) {
            throw Refused(CellarErrors.WINE_DUPLICATE, mapOf("index" to twin.index))
        }
    }

    private fun identityOf(wine: NewWine): WineIdentity? =
        WineIdentity.of(
            wine.facts,
            wine.listing.name
                ?.values
                ?.values
                .orEmpty(),
        )

    private fun insert(
        account: AccountId,
        facts: WineFacts,
        listing: NewListing,
        languages: Languages,
    ): WineRecord {
        val created = listings.create(account, listing, languages)
        val wine = Wine.add(created.id, account, facts, clock.instant())
        wines.insert(wine)
        events.publish(WineAdded(events.header(), wine.listing))
        return WineRecord(wine, created, languages)
    }

    private fun changedListing(
        wine: Wine,
        change: ListingChange,
    ): WineRecord {
        val languages = accounts.get(wine.account).languages
        if (!change.changed) return WineRecord(wine, change.listing, languages)
        val updated =
            checkNotNull(wines.update(wine)) { "${wine.listing} moved on while it was locked" }
        events.publish(WineChanged(events.header(), wine.listing))
        return WineRecord(updated, change.listing, languages)
    }

    private fun changedWine(
        wine: Wine,
        changed: Boolean,
    ): WineRecord {
        val languages = accounts.get(wine.account).languages
        val listing = listings.get(wine.account, wine.listing)
        if (!changed) return WineRecord(wine, listing, languages)
        val updated =
            checkNotNull(wines.update(wine)) { "${wine.listing} moved on while it was locked" }
        events.publish(WineChanged(events.header(), wine.listing))
        return WineRecord(updated, listing, languages)
    }

    private fun lockAt(
        account: AccountId,
        id: ListingId,
        version: Long,
    ): Wine {
        val wine = wines.lock(account, id) ?: throw NotFound(CellarErrors.WINE_NOT_FOUND)
        if (wine.version != version) throw Conflict(PlatformErrors.CONFLICT_STALE)
        return wine
    }
}
