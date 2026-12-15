package com.lumeserve.api.account.testing

import com.lumeserve.api.account.internal.core.application.port.AccountRepository
import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.testing.fixtures.module.FixtureCommand
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

@TestComponent
class AccountBuilder(
    private val accounts: AccountRepository,
    private val command: FixtureCommand,
    private val clock: Clock,
) {
    @Transactional
    @Suppress("LongParameterList")
    fun anAccount(
        @InAccount id: AccountId = AccountId.new(Clock.systemUTC()),
        name: AccountName = AccountName.of("Account ${UUID.randomUUID()}"),
        products: Set<Module> = emptySet(),
        logo: FileKey? = null,
        whatsapp: PhoneNumber? = null,
        address: PublicAddress? = null,
        languages: Languages = Languages.DEFAULT,
    ): Account {
        command.logUnlessRunning(id)
        val opened = Account.open(id, name, clock.instant())
        val account =
            Account(
                opened.id,
                name,
                logo,
                whatsapp,
                emptySet(),
                address,
                languages,
                opened.openedAt,
                opened.version,
            )
        products.forEach(account::turnOn)
        accounts.insert(account)
        return account
    }

    @Transactional(readOnly = true)
    fun load(
        @InAccount id: AccountId,
    ): Account = checkNotNull(accounts.find(id))

    @Transactional
    fun lock(
        @InAccount id: AccountId,
    ): Account = checkNotNull(accounts.lock(id))

    @Transactional
    fun save(
        @InAccount id: AccountId,
        account: Account,
        now: Instant,
    ): Boolean {
        command.logUnlessRunning(id)
        return accounts.update(account, now)
    }
}
