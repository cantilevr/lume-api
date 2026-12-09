package com.lumeserve.api.cellar.internal.core.application.port

import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId

interface WineRepository {
    fun find(
        account: AccountId,
        id: ListingId,
    ): Wine?

    fun insert(wine: Wine)
}
