package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.MembershipRepository
import com.lumeserve.api.identity.internal.core.application.port.PersonRepository
import com.lumeserve.api.identity.internal.core.domain.Person
import com.lumeserve.api.identity.internal.core.domain.Role
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.PersonId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class PersonReader(
    private val people: PersonRepository,
    private val memberships: MembershipRepository,
) {
    @Transactional(readOnly = true)
    @OutsideAccount
    fun get(person: PersonId): Person =
        checkNotNull(people.find(person)) { "$person doesn't exist" }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun accountOwnedBy(email: Email): AccountId? =
        people.findByEmail(email)?.let { memberships.ownedAccountOf(it.id) }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun accountsOf(person: PersonId): List<AccountId> = memberships.accountsOf(person)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun ownersOf(accounts: Collection<AccountId>): Map<AccountId, List<Email>> =
        memberships.ownersOf(accounts)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun roleIn(
        person: PersonId,
        account: AccountId,
    ): Role? = memberships.find(account, person)?.role
}
