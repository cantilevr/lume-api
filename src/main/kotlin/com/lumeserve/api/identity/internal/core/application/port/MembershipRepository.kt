package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.internal.core.domain.Membership
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.PersonId

interface MembershipRepository {
    fun find(
        account: AccountId,
        person: PersonId,
    ): Membership?

    fun ownedAccountOf(person: PersonId): AccountId?

    fun accountsOf(person: PersonId): List<AccountId>

    fun ownersOf(accounts: Collection<AccountId>): Map<AccountId, List<Email>>

    fun insert(membership: Membership)
}
