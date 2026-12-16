package com.lumeserve.api.account.internal.core.application.service

import com.lumeserve.api.account.AccountAddress
import com.lumeserve.api.account.internal.core.application.port.AccountRepository
import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.platform.command.EveryAccount
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Module
import com.lumeserve.api.shared.PersonId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class AccountReader(
    private val accounts: AccountRepository,
    private val identity: IdentityApi,
) {
    @Transactional(readOnly = true)
    fun get(
        @InAccount id: AccountId,
    ): Account = accounts.find(id) ?: throw NotFound(AccountErrors.ACCOUNT_NOT_FOUND)

    @Transactional(readOnly = true)
    fun find(
        @InAccount id: AccountId,
    ): Account? = accounts.find(id)

    @Transactional(readOnly = true)
    @EveryAccount
    fun openIds(): List<AccountId> = accounts.ids()

    @Transactional(readOnly = true)
    @EveryAccount
    fun page(request: PageRequest): Page<Account> =
        accounts.page(request).let { page ->
            if (request.count) page.copy(total = accounts.count()) else page
        }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun ownersOf(accounts: Collection<AccountId>): Map<AccountId, List<Email>> =
        identity.ownersOf(accounts)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun accountOwnedBy(email: Email): AccountId? = identity.accountOwnedBy(email)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun idsOf(person: PersonId): List<AccountId> = identity.accountsOf(person)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun byAddress(address: PublicAddress): AccountId? = accounts.findByAddress(address)

    @Transactional(readOnly = true)
    @EveryAccount
    fun addressesWith(
        product: Module,
        request: PageRequest,
    ): Page<AccountAddress> = accounts.addressesWith(product, request)
}
