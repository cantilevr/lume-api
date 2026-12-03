package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.port.PersonRepository
import com.lumeserve.api.identity.internal.core.application.view.MeView
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.LinkRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.web.Change
import com.lumeserve.api.shared.Language
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Import(IdentityFixtures::class)
class ChangeMyLanguageTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val people: PersonBuilder,
    private val repository: PersonRepository,
    private val rows: LinkRows,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `changes the person's language and raises its version`() {
        // given
        val person = people.aPerson(language = Language.PT)

        // when
        val me = change(person, Change.Set(Language.EN))

        // then
        me shouldBe MeView.from(stored(person))
        me.language shouldBe Language.EN
        stored(person).version shouldBe person.person.version + 1
    }

    @Test
    fun `writes nothing when the language is the one it has`() {
        // given
        val person = people.aPerson(language = Language.EN)

        // when
        val me = change(person, Change.Set(Language.EN))

        // then
        me.language shouldBe Language.EN
        stored(person).version shouldBe person.person.version
    }

    @Test
    fun `writes nothing when the language is kept`() {
        // given
        val person = people.aPerson(language = Language.EN)

        // when
        val me = change(person, Change.Keep)

        // then
        me.language shouldBe Language.EN
        stored(person).version shouldBe person.person.version
    }

    @Nested
    @Isolated
    inner class `Racing another change` {
        @Test
        fun `a change waiting on another applies after it, and the last one wins`() {
            // given
            val person = people.aPerson(language = Language.PT)
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val holder = AtomicInteger()

            // when
            val me =
                Executors.newFixedThreadPool(2).use { pool ->
                    val first =
                        pool.submit {
                            rows.changingLanguageHeld(
                                person.person.id,
                                Language.EN,
                                held,
                                release,
                                holder,
                            )
                        }
                    held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true
                    val second = pool.submit<MeView> { change(person, Change.Set(Language.PT)) }
                    eventually { rows.waitingBehind(holder.get()) shouldBe 1 }
                    release.countDown()
                    first.get()
                    second.get(WAIT_SECONDS, TimeUnit.SECONDS)
                }

            // then
            me.language shouldBe Language.PT
            stored(person).language shouldBe Language.PT
            stored(person).version shouldBe person.person.version + 2
        }
    }

    private fun change(
        person: TestPerson,
        language: Change<Language>,
    ): MeView = send(ChangeMyLanguage.Command(person.person.id, language), by = person.actor)

    private fun stored(person: TestPerson) = checkNotNull(repository.find(person.person.id))

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
