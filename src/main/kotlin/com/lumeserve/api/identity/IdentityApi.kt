package com.lumeserve.api.identity

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.MagicLinkId
import com.lumeserve.api.shared.PersonId

interface IdentityApi {
    fun accountOwnedBy(email: Email): AccountId?

    fun inviteOwner(
        account: AccountId,
        email: Email,
        name: PersonName?,
        language: Language,
    )

    fun accountsOf(person: PersonId): List<AccountId>

    fun ownersOf(accounts: Collection<AccountId>): Map<AccountId, List<Email>>

    fun person(id: PersonId): PersonSummary

    fun issueLink(link: MagicLinkId): IssuedLink?
}
