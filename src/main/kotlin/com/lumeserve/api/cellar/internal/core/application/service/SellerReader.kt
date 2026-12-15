package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Service

/** Finds the seller behind a shared link's address, with no transaction of its own. */
@Service
class SellerReader(
    private val accounts: AccountApi,
) {
    /** None when no account has the address, it isn't valid, or the account has Cellar off. */
    fun resolve(address: String): Seller? {
        val account = accounts.byAddress(address) ?: return null
        val details = accounts.get(account)
        return if (Module.CELLAR in details.products) Seller(account, details) else null
    }
}
