package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.service.SessionReader
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import

@Import(IdentityFixtures::class)
class SignOutTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val sessions: SessionReader,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `ends the session it was sent with, and leaves the person's other sessions`() {
        // given
        val person = people.aPerson()
        val here = signedIn.signIn(person)
        val elsewhere = signedIn.signIn(person)
        val session = signedIn.sessionOf(here)

        // when
        send(SignOut.Command(session.id), by = PersonActor(person.person.id, session.id))

        // then
        sessions.active(here.hash()).shouldBeNull()
        signedIn.sessionOf(here).endedAt shouldBe clock.now()
        sessions.active(elsewhere.hash()).shouldNotBeNull()
    }
}
