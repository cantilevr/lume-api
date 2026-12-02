package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.events.SignInLinkRequested
import com.lumeserve.api.identity.internal.core.application.port.MagicLinkRepository
import com.lumeserve.api.identity.internal.core.application.port.MembershipRepository
import com.lumeserve.api.identity.internal.core.application.port.PersonRepository
import com.lumeserve.api.identity.internal.core.domain.LinkPurpose
import com.lumeserve.api.identity.internal.core.domain.MagicLink
import com.lumeserve.api.identity.internal.core.domain.Membership
import com.lumeserve.api.identity.internal.core.domain.Person
import com.lumeserve.api.identity.internal.core.domain.PersonName
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.event.EventPublisher
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.MagicLinkId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import com.lumeserve.api.identity.LinkPurpose as RequestedPurpose

@Service
class PersonStore(
    private val people: PersonRepository,
    private val memberships: MembershipRepository,
    private val links: MagicLinkRepository,
    private val events: EventPublisher,
    private val clock: Clock,
) {
    @Transactional
    fun inviteOwner(
        @InAccount account: AccountId,
        email: Email,
        name: PersonName?,
        language: Language,
    ) {
        val now = clock.instant().truncatedTo(ChronoUnit.MICROS)
        val person = personWith(email, name, language, now)
        ensureOwner(account, person, now)
        cancelOpenLinks(person, now)
        val link = requestLink(person, LinkPurpose.INVITE, now)
        publishRequested(person, link, RequestedPurpose.INVITE, account)
    }

    private fun personWith(
        email: Email,
        name: PersonName?,
        language: Language,
        now: Instant,
    ): Person =
        people.findByEmail(email)
            ?: Person.create(name ?: refuseNoName(), email, language, now).also(people::insert)

    private fun refuseNoName(): Nothing =
        throw Invalid(listOf(FieldError(NAME_FIELD, ErrorCode(IdentityErrors.NAME_REQUIRED))))

    private fun ensureOwner(
        account: AccountId,
        person: Person,
        now: Instant,
    ) {
        if (memberships.find(account, person.id) == null) {
            memberships.insert(Membership.owner(account, person.id, now))
        }
    }

    private fun cancelOpenLinks(
        person: Person,
        now: Instant,
    ) {
        links.lockLinksOf(person.id).filter { it.isOpen }.forEach { link ->
            link.cancel(now)
            check(links.update(link)) { "${link.id} changed while it was being cancelled" }
        }
    }

    private fun requestLink(
        person: Person,
        purpose: LinkPurpose,
        now: Instant,
    ): MagicLinkId = MagicLink.request(person.id, purpose, now).also(links::insert).id

    private fun publishRequested(
        person: Person,
        link: MagicLinkId,
        purpose: RequestedPurpose,
        account: AccountId?,
    ) {
        events.publish(SignInLinkRequested(events.header(), person.id, link, purpose, account))
    }

    private companion object {
        const val NAME_FIELD = "person.name"
    }
}
