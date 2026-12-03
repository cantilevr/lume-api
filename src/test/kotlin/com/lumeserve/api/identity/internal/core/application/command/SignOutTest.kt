package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.service.SessionReader
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.LinkRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Import(IdentityFixtures::class)
class SignOutTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val sessions: SessionReader,
    private val store: SessionStore,
    private val rows: LinkRows,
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

    @Nested
    @Isolated
    inner class `Racing the hourly touch` {
        @Test
        fun `a sign-out waiting on a touch still ends the session`() {
            // given
            val token = signedIn.signIn(people.aPerson())
            val session = signedIn.sessionOf(token)
            clock.advance(Duration.ofHours(1))

            // when
            whileHeld({ h, r, p -> rows.touchingHeld(session.id, h, r, p) }) {
                send(SignOut.Command(session.id), by = PersonActor(session.person, session.id))
            }

            // then
            sessions.active(token.hash()).shouldBeNull()
            signedIn.sessionOf(token).lastUsedAt shouldBe clock.now()
        }

        @Test
        fun `a touch waiting on a sign-out leaves the session ended`() {
            // given
            val token = signedIn.signIn(people.aPerson())
            val session = signedIn.sessionOf(token)
            clock.advance(Duration.ofHours(1))

            // when
            val touched =
                whileHeld({ h, r, p -> rows.signingOutHeld(session.id, h, r, p) }) {
                    store.touch(session.id)
                }

            // then
            touched shouldBe false
            sessions.active(token.hash()).shouldBeNull()
            signedIn.sessionOf(token).lastUsedAt shouldBe session.lastUsedAt
        }

        @Test
        fun `a touch waiting on another finds it's no longer due`() {
            // given
            val token = signedIn.signIn(people.aPerson())
            val session = signedIn.sessionOf(token)
            clock.advance(Duration.ofHours(1))

            // when
            val touched =
                whileHeld({ h, r, p -> rows.touchingHeld(session.id, h, r, p) }) {
                    store.touch(session.id)
                }

            // then
            touched shouldBe false
            signedIn.sessionOf(token).version shouldBe session.version + 1
        }

        private fun <R> whileHeld(
            hold: (CountDownLatch, CountDownLatch, AtomicInteger) -> Unit,
            waiting: () -> R,
        ): R {
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val holder = AtomicInteger()
            return Executors.newFixedThreadPool(2).use { pool ->
                val first = pool.submit { hold(held, release, holder) }
                held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true
                val second = pool.submit<R> { waiting() }
                eventually { rows.waitingBehind(holder.get()) shouldBe 1 }
                release.countDown()
                first.get()
                second.get(WAIT_SECONDS, TimeUnit.SECONDS)
            }
        }
    }

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
