package com.lumeserve.api.identity.internal.core.application.query

import com.lumeserve.api.identity.internal.core.application.view.MeView
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.shared.Language
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock

@Import(IdentityFixtures::class)
class GetMeTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val people: PersonBuilder,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `answers the person who asks`() {
        // given
        val person = people.aPerson(language = Language.EN)

        // when
        val me = ask(GetMe.Query(person.person.id), by = person.actor)

        // then
        me shouldBe
            MeView(person.person.id, person.person.name.value, person.person.email, Language.EN)
    }

    @Test
    fun `refuses the anonymous actor`() {
        // given
        val person = people.aPerson()

        // when / then
        shouldThrow<Unauthenticated> { ask(GetMe.Query(person.person.id), by = AnonymousActor) }
    }
}
