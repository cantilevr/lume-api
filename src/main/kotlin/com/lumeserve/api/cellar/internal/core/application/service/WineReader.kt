package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.cellar.internal.core.application.port.WineRepository
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.listing.ListingApi
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.error.NotFound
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
}
