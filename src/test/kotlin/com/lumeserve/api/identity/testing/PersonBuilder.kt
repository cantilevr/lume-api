package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.MEMBERSHIP
import com.lumeserve.api.identity.internal.core.application.port.MembershipRepository
import com.lumeserve.api.identity.internal.core.application.port.PersonRepository
import com.lumeserve.api.identity.internal.core.domain.Membership
import com.lumeserve.api.identity.internal.core.domain.Person
import com.lumeserve.api.identity.internal.core.domain.PersonName
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.testing.fixtures.module.FixtureCommand
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@TestComponent
class PersonBuilder(
    private val people: PersonRepository,
    private val memberships: MembershipRepository,
    private val command: FixtureCommand,
    private val clock: Clock,
    private val db: DSLContext,
) {
    @Transactional
    @OutsideAccount
    fun aPerson(
        email: Email = randomEmail(),
        name: PersonName = PersonName.of("Person ${UUID.randomUUID()}"),
        language: Language = Language.PT,
    ): TestPerson = TestPerson.of(insertPerson(email, name, language))

    @Transactional
    fun anOwner(
        @InAccount account: AccountId,
    ): TestPerson {
        val person =
            insertPerson(randomEmail(), PersonName.of("Owner ${UUID.randomUUID()}"), Language.PT)
        command.logUnlessRunning(account)
        memberships.insert(Membership.owner(account, person.id, now()))
        return TestPerson.of(person)
    }

    @Transactional
    fun makeOwner(
        @InAccount account: AccountId,
        person: TestPerson,
    ): Membership {
        command.logUnlessRunning(account)
        return Membership.owner(account, person.person.id, now()).also(memberships::insert)
    }

    @Transactional
    fun removeMembership(
        @InAccount account: AccountId,
        person: TestPerson,
    ) {
        command.logUnlessRunning(account)
        db
            .deleteFrom(MEMBERSHIP)
            .where(MEMBERSHIP.ACCOUNT_ID.eq(account.value))
            .and(MEMBERSHIP.PERSON_ID.eq(person.person.id.value))
            .execute()
    }

    private fun insertPerson(
        email: Email,
        name: PersonName,
        language: Language,
    ): Person = Person.create(name, email, language, now()).also(people::insert)

    private fun now() = clock.instant()

    companion object {
        fun randomEmail(): Email = Email.of("${UUID.randomUUID()}@people.test")
    }
}

data class TestPerson(
    val person: Person,
    val actor: PersonActor,
) {
    companion object {
        fun of(person: Person) =
            TestPerson(person, PersonActor(person.id, SessionId(UUID.randomUUID())))
    }
}
