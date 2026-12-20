package com.lumeserve.api.identity.internal.core.application.api

import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.IssuedLink
import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.identity.PersonSummary
import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.LinkStore
import com.lumeserve.api.identity.internal.core.application.service.PersonReader
import com.lumeserve.api.identity.internal.core.application.service.PersonStore
import com.lumeserve.api.identity.internal.core.domain.LinkPurpose
import com.lumeserve.api.identity.internal.core.domain.Role
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionCatalogue
import com.lumeserve.api.platform.security.PermissionGate
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SystemActor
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
    private val catalogue: PermissionCatalogue,
) : IdentityApi,
    PermissionGate {
    override fun accountOwnedBy(email: Email): AccountId? = reader.accountOwnedBy(email)

    override fun inviteOwner(
        account: AccountId,
        email: Email,
        name: PersonName?,
        language: Language,
    ) = store.inviteOwner(account, email, name?.let { DomainName.of(it.value) }, language)

    override fun accountsOf(person: PersonId): List<AccountId> = reader.accountsOf(person)

    override fun ownersOf(accounts: Collection<AccountId>): Map<AccountId, List<Email>> =
        reader.ownersOf(accounts)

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

    override fun allows(
        actor: Actor,
        account: AccountId?,
        permission: Permission,
    ): Boolean =
        permission in catalogue.own(actor) ||
            (permission in grantable(actor) && roleOf(actor, account)?.grants(permission) == true)

    override fun granted(
        actor: Actor,
        account: AccountId,
    ): Set<Permission> =
        roleOf(actor, account)
            ?.let { role -> grantable(actor).filter(role::grants).toSet() }
            .orEmpty()

    private fun grantable(actor: Actor): Set<Permission> =
        if (actor is AgentActor) catalogue.openToAgents else catalogue.roles

    private fun roleOf(
        actor: Actor,
        account: AccountId?,
    ): Role? {
        if (account == null) return null
        return when (actor) {
            is PersonActor -> {
                reader.roleIn(actor.person, account)
            }

            is AgentActor -> {
                if (actor.account != account) {
                    null
                } else {
                    reader
                        .roleIn(actor.person, account)
                        ?.takeIf { it.grants(IdentityPermissions.AGENTS_CONNECT) }
                }
            }

            AnonymousActor, AdminActor, SystemActor -> {
                null
            }
        }
    }

    private fun frontPurpose(purpose: LinkPurpose): FrontPurpose =
        when (purpose) {
            LinkPurpose.SIGN_IN -> FrontPurpose.SIGN_IN
            LinkPurpose.INVITE -> FrontPurpose.INVITE
        }
}
