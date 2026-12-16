package com.lumeserve.api.account.internal.core.application.port

import com.lumeserve.api.account.AccountAddress
import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import java.time.Instant

interface AccountRepository {
    fun find(id: AccountId): Account?

    fun lock(id: AccountId): Account?

    fun ids(): List<AccountId>

    fun page(request: PageRequest): Page<Account>

    fun count(): Long

    fun findByAddress(address: PublicAddress): AccountId?

    /** The accounts with [product] on that have an address, by address; seen only across every account. */
    fun addressesWith(
        product: Module,
        request: PageRequest,
    ): Page<AccountAddress>

    fun insert(account: Account)

    fun update(
        account: Account,
        now: Instant,
    ): Boolean
}
