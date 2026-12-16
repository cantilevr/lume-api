package com.lumeserve.api.account.internal.core.application.api

import com.lumeserve.api.account.AccountAddress
import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.account.AccountSummary
import com.lumeserve.api.account.internal.core.application.service.AccountReader
import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.platform.jobs.AccountDirectory
import com.lumeserve.api.platform.security.ProductGate
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Component

@Component
class AccountApiImpl(
    private val reader: AccountReader,
    private val logos: LogoFiles,
) : AccountApi,
    ProductGate,
    AccountDirectory {
    override fun get(accountId: AccountId): AccountSummary =
        reader.get(accountId).let { account ->
            AccountSummary(
                account.id,
                account.name.value,
                account.logo?.let { logos.publicUrl(it).toString() },
                account.whatsapp?.international,
                account.products,
                account.languages,
            )
        }

    override fun byAddress(address: String): AccountId? =
        PublicAddress.parse(address)?.let(reader::byAddress)

    override fun addressesWith(
        product: Module,
        page: PageRequest,
    ): Page<AccountAddress> = reader.addressesWith(product, page)

    override fun hasProduct(
        account: AccountId,
        product: Module,
    ): Boolean = reader.find(account)?.products?.contains(product) == true

    override fun openAccounts(): List<AccountId> = reader.openIds()
}
