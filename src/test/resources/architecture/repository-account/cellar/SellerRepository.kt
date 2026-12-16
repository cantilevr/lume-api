package com.lumeserve.api.cellar.internal.core.application.port

import com.lumeserve.api.shared.AccountId

interface SellerRepository {
    fun withPublished(accounts: Set<AccountId>): Set<AccountId>

    fun all(): Set<AccountId>
}
