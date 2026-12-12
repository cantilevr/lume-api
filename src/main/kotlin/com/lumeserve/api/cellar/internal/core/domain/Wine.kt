package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileRules
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import java.time.Instant

class Wine(
    val listing: ListingId,
    val account: AccountId,
    facts: WineFacts,
    sheet: FileKey?,
    status: WineStatus,
    val createdAt: Instant,
    val version: Long,
) {
    var facts = facts
        private set

    var sheet = sheet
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

    fun changeSheet(key: FileKey): Boolean {
        if (key == sheet) return false
        sheet = key
        return true
    }

    fun removeSheet(): Boolean {
        if (sheet == null) return false
        sheet = null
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
        val SHEET_RULES =
            FileRules(
                types = setOf(FileType.PDF),
                maxSize = 10L * 1024 * 1024,
                wrongType = CellarErrors.SHEET_WRONG_TYPE,
                tooLarge = CellarErrors.SHEET_TOO_LARGE,
                notUploaded = CellarErrors.SHEET_NOT_UPLOADED,
            )

        fun add(
            listing: ListingId,
            account: AccountId,
            facts: WineFacts,
            now: Instant,
        ) = Wine(listing, account, facts, sheet = null, WineStatus.DRAFT, now, version = 0)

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
