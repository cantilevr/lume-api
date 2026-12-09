package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import java.time.Instant

class Wine(
    val listing: ListingId,
    val account: AccountId,
    facts: WineFacts,
    status: WineStatus,
    val createdAt: Instant,
    val version: Long,
) {
    var facts = facts
        private set

    var status = status
        private set

    fun changeFacts(
        facts: WineFacts,
        listing: WineListing,
    ): Boolean {
        if (status == WineStatus.PUBLISHED) refuseIncomplete(facts, listing)
        if (facts == this.facts) return false
        this.facts = facts
        return true
    }

    fun publish(listing: WineListing): Boolean {
        if (status == WineStatus.PUBLISHED) return false
        refuseIncomplete(facts, listing)
        status = WineStatus.PUBLISHED
        return true
    }

    fun unpublish(): Boolean {
        if (status == WineStatus.DRAFT) return false
        status = WineStatus.DRAFT
        return true
    }

    fun missing(listing: WineListing): List<String> = missingIn(facts, listing)

    companion object {
        fun add(
            listing: ListingId,
            account: AccountId,
            facts: WineFacts,
            now: Instant,
        ) = Wine(listing, account, facts, WineStatus.DRAFT, now, version = 0)

        private fun missingIn(
            facts: WineFacts,
            listing: WineListing,
        ): List<String> =
            listOfNotNull(
                "producer".takeIf { facts.producer == null },
                "alcohol".takeIf { facts.alcohol == null },
                "name".takeIf { !listing.named },
                "offers".takeIf { listing.offers.isEmpty() },
            )

        private fun refuseIncomplete(
            facts: WineFacts,
            listing: WineListing,
        ) {
            val missing = missingIn(facts, listing)
            if (missing.isNotEmpty()) {
                throw Refused(CellarErrors.WINE_INCOMPLETE, mapOf("missing" to missing))
            }
        }
    }
}
