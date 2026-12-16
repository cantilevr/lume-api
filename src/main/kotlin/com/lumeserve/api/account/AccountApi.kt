package com.lumeserve.api.account

import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module

interface AccountApi {
    fun get(accountId: AccountId): AccountSummary

    /** The account with this public address, as typed in a link; none for an invalid one. */
    fun byAddress(address: String): AccountId?

    /** A page of the accounts with [product] on that have an address, sorted by address. */
    fun addressesWith(
        product: Module,
        page: PageRequest,
    ): Page<AccountAddress>
}
