package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField
import com.lumeserve.api.cellar.internal.core.application.port.WineQuery
import com.lumeserve.api.cellar.internal.core.application.port.WineRepository
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.listing.ListingApi
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class WineReader(
    private val wines: WineRepository,
    private val listings: ListingApi,
    private val accounts: AccountApi,
) {
    @Transactional(readOnly = true)
    fun get(
        @InAccount account: AccountId,
        id: ListingId,
    ): WineRecord {
        val wine = wines.find(account, id) ?: throw NotFound(CellarErrors.WINE_NOT_FOUND)
        return WineRecord(wine, listings.get(account, id), accounts.get(account).languages)
    }

    @Transactional(readOnly = true)
    fun page(
        @InAccount account: AccountId,
        request: PageRequest,
        query: WineQuery,
    ): Page<WineRecord> {
        val page = wines.page(request, query)
        val total = if (request.count) wines.count(query) else null
        val listings = listings.getAll(account, page.items.map { it.listing })
        val languages = accounts.get(account).languages
        val records =
            page.items.zip(listings) { wine, listing -> WineRecord(wine, listing, languages) }
        return Page(records, page.next, total)
    }

    @Transactional(readOnly = true)
    fun suggest(
        // Read by @InAccount's aspect, for the row-level security, not by the body.
        @Suppress("UnusedParameter") @InAccount account: AccountId,
        field: SuggestionField,
        prefix: String,
    ): List<String> = wines.suggest(field, prefix)

    @Transactional(readOnly = true)
    fun filesInUse(
        @InAccount account: AccountId,
    ): Set<FileKey> = wines.sheetKeys(account)
}
