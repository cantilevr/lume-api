package com.lumeserve.api.identity.internal.core.application.api

import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.IssuedLink
import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.identity.PersonSummary
import com.lumeserve.api.identity.internal.core.application.service.LinkStore
import com.lumeserve.api.identity.internal.core.application.service.PersonReader
import com.lumeserve.api.identity.internal.core.application.service.PersonStore
import com.lumeserve.api.identity.internal.core.domain.LinkPurpose
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.MagicLinkId
import com.lumeserve.api.shared.PersonId
import org.springframework.stereotype.Component
import com.lumeserve.api.identity.LinkPurpose as FrontPurpose
import com.lumeserve.api.identity.internal.core.domain.PersonName as DomainName

@Component
class IdentityApiImpl(
    private val store: PersonStore,
    private val reader: PersonReader,
    private val linkStore: LinkStore,
) : IdentityApi {
    override fun accountOwnedBy(email: Email): AccountId? = reader.accountOwnedBy(email)

    override fun inviteOwner(
        account: AccountId,
        email: Email,
        name: PersonName?,
        language: Language,
    ) = store.inviteOwner(account, email, name?.let { DomainName.of(it.value) }, language)

    override fun person(id: PersonId): PersonSummary =
        reader.get(id).let {
            PersonSummary(it.id, PersonName.of(it.name.value), it.email, it.language)
        }

    override fun issueLink(link: MagicLinkId): IssuedLink? =
        linkStore.issue(link)?.let { issued ->
            IssuedLink(
                issued.link.id,
                issued.token.value,
                frontPurpose(issued.link.purpose),
                checkNotNull(issued.link.issuedAt),
                checkNotNull(issued.link.expiresAt),
            )
        }

    private fun frontPurpose(purpose: LinkPurpose): FrontPurpose =
        when (purpose) {
            LinkPurpose.SIGN_IN -> FrontPurpose.SIGN_IN
            LinkPurpose.INVITE -> FrontPurpose.INVITE
        }
}
