package com.lumeserve.api.account.internal.core.application.service

import com.lumeserve.api.account.events.LanguagesChanged
import com.lumeserve.api.account.internal.core.application.command.InviteOwner
import com.lumeserve.api.account.internal.core.application.port.AccountRepository
import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.LockSpace
import com.lumeserve.api.platform.command.TransactionLocks
import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.event.EventPublisher
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.web.Change
import com.lumeserve.api.platform.web.or
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant

@Service
class AccountStore(
    private val accounts: AccountRepository,
    private val identity: IdentityApi,
    private val locks: TransactionLocks,
    private val events: EventPublisher,
    private val clock: Clock,
) {
    @Transactional
    fun invite(
        @InAccount id: AccountId,
        command: InviteOwner.Command,
        expectsNew: Boolean,
    ): InviteOwner.Invited {
        val now = clock.instant()
        lockEmail(command.email)
        refuseUnlessStillAsExpected(id, command.email, expectsNew)
        val account =
            if (expectsNew) {
                open(id, checkNotNull(command.accountName), command.products, now)
            } else {
                turnOnAll(id, command.products, now)
            }
        identity.inviteOwner(id, command.email, command.ownerName, command.language)
        return InviteOwner.Invited(id, expectsNew, account.products)
    }

    @Transactional
    fun changeDetails(
        @InAccount id: AccountId,
        version: Long,
        name: Change<AccountName>,
        whatsapp: Change<PhoneNumber?>,
    ): Account {
        val account = findAt(id, version)
        return save(
            account,
            account.changeDetails(name.or(account.name), whatsapp.or(account.whatsapp)),
        )
    }

    @Transactional
    fun changeLogo(
        @InAccount id: AccountId,
        version: Long,
        logo: FileKey,
    ): Account {
        val account = findAt(id, version)
        return save(account, account.changeLogo(logo))
    }

    @Transactional
    fun removeLogo(
        @InAccount id: AccountId,
        version: Long,
    ): Account {
        val account = findAt(id, version)
        return save(account, account.removeLogo())
    }

    @Transactional
    fun claimAddress(
        @InAccount id: AccountId,
        address: PublicAddress,
    ): Account {
        val account = locked(id)
        if (account.claimAddress(address)) {
            check(accounts.update(account, clock.instant())) { "$id changed while claiming" }
        }
        return account
    }

    @Transactional
    fun changeLanguages(
        @InAccount id: AccountId,
        version: Long,
        languages: Languages,
    ): Account {
        val account = findAt(id, version)
        if (!account.changeLanguages(languages)) return account
        val saved = save(account, changed = true)
        events.publish(LanguagesChanged(events.header(), account.removedLanguages))
        return saved
    }

    @Transactional
    fun turnOn(
        @InAccount id: AccountId,
        product: Module,
    ) = change(id) { it.turnOn(product) }

    @Transactional
    fun turnOff(
        @InAccount id: AccountId,
        product: Module,
    ) = change(id) { it.turnOff(product) }

    private fun change(
        id: AccountId,
        turn: (Account) -> Boolean,
    ) {
        val account = locked(id)
        if (!turn(account)) return
        check(accounts.update(account, clock.instant())) { "$id changed while turning a product" }
    }

    private fun locked(id: AccountId): Account =
        accounts.lock(id) ?: throw NotFound(AccountErrors.ACCOUNT_NOT_FOUND)

    private fun save(
        account: Account,
        changed: Boolean,
    ): Account {
        if (!changed) return account
        val updated = accounts.update(account, clock.instant())
        if (!updated) throw Conflict(PlatformErrors.CONFLICT_STALE)
        return checkNotNull(accounts.find(account.id)) { "${account.id} was just updated" }
    }

    private fun findAt(
        id: AccountId,
        version: Long,
    ): Account {
        val account = accounts.find(id) ?: throw NotFound(AccountErrors.ACCOUNT_NOT_FOUND)
        if (account.version != version) throw Conflict(PlatformErrors.CONFLICT_STALE)
        return account
    }

    private fun lockEmail(email: Email) = locks.lock(LockSpace.INVITE_EMAIL, email.value)

    private fun refuseUnlessStillAsExpected(
        id: AccountId,
        email: Email,
        expectsNew: Boolean,
    ) {
        val owned = identity.accountOwnedBy(email)
        val expected = if (expectsNew) null else id
        if (owned != expected) throw Conflict(AccountErrors.INVITE_IN_PROGRESS)
    }

    private fun open(
        id: AccountId,
        name: AccountName,
        products: Set<Module>,
        now: Instant,
    ): Account =
        Account.open(id, name, now).also { account ->
            products.forEach(account::turnOn)
            accounts.insert(account)
        }

    private fun turnOnAll(
        id: AccountId,
        products: Set<Module>,
        now: Instant,
    ): Account {
        val account = checkNotNull(accounts.lock(id)) { "$id is owned, so it exists" }
        val changed = products.map(account::turnOn).any { it }
        if (changed) check(accounts.update(account, now)) { "$id changed while turning on" }
        return account
    }
}
