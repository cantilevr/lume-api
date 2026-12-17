package com.lumeserve.api.account

import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module

interface AccountApi {
    fun get(accountId: AccountId): AccountSummary

    fun byAddress(address: String): AccountId?

    fun addressesWith(
        product: Module,
        page: PageRequest,
    ): Page<AccountAddress>
}
