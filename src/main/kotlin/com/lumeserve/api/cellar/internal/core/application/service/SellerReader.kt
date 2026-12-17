package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Service

@Service
class SellerReader(
    private val accounts: AccountApi,
) {
    fun resolve(address: String): Seller? {
        val account = accounts.byAddress(address) ?: return null
        val details = accounts.get(account)
        return if (Module.CELLAR in details.products) Seller(account, details) else null
    }
}
