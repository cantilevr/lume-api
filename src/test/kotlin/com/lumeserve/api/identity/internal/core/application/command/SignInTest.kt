package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.LinkPurpose
import com.lumeserve.api.identity.internal.core.application.port.MagicLinkRepository
import com.lumeserve.api.identity.internal.core.application.service.SessionReader
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.LinkRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Import(IdentityFixtures::class)
class SignInTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val links: MagicLinkRepository,
    private val sessions: SessionReader,
    private val rows: LinkRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `A live link` {
        @Test
        fun `is marked used, and opens a session for its person with the browser it came from`() {
            // given
            val person = people.aPerson()
            val link = signedIn.aLiveLink(person)

            // when
            val opened = signIn(link.token, userAgent = "Firefox on a Mac")

            // then
            val session = sessions.active(opened.token.hash()).shouldNotBeNull()
            session.person shouldBe person.person.id
            session.userAgent shouldBe "Firefox on a Mac"
            opened.expiresAt shouldBe clock.now() + Duration.ofDays(30)
            opened.token shouldNotBe link.token
            links.findByTokenHash(link.token.hash()).shouldNotBeNull().usedAt shouldBe clock.now()
        }

        @Test
        fun `ends the session the browser was signed in with`() {
            // given
            val person = people.aPerson()
            val before = signedIn.signIn(person)
            val link = signedIn.aLiveLink(person)

            // when
            val opened =
                send(
                    SignIn.Command(link.token, "lume-test", signedIn.sessionOf(before).id),
                    by = AnonymousActor,
                )

            // then
            sessions.active(before.hash()).shouldBeNull()
            sessions.active(opened.token.hash()).shouldNotBeNull()
        }

        @Test
        fun `from an invite opens a session too`() {
            // given
            val person = people.aPerson()
            val link = signedIn.aLiveLink(person, LinkPurpose.INVITE)

            // when
            val opened = signIn(link.token)

            // then
            sessions.active(opened.token.hash()).shouldNotBeNull().person shouldBe person.person.id
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `when no link has the token`() {
            refusedWith(Token.generate())
        }

        @Test
        fun `when the link was issued again, for its old token`() {
            // given
            val person = people.aPerson()
            val link = signedIn.aLiveLink(person)
            signedIn.issueAgain(link.id)

            refusedWith(link.token)
        }

        @Test
        fun `when the link was used`() {
            // given
            val link = signedIn.aLiveLink(people.aPerson())
            signIn(link.token)

            refusedWith(link.token)
        }

        @Test
        fun `when the link was cancelled`() {
            // given
            val link = signedIn.aLiveLink(people.aPerson())
            people.cancelLink(link.id)

            refusedWith(link.token)
        }

        @Test
        fun `when another sign-in with the token used the link first`() {
            // given
            val link = signedIn.aLiveLink(people.aPerson())
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val holder = AtomicInteger()
            val failure =
                Executors.newFixedThreadPool(2).use { pool ->
                    val first =
                        pool.submit {
                            rows.signingInHeld(
                                link.token,
                                held,
                                release,
                                holder,
                            )
                        }
                    held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

                    // when
                    val second = pool.submit<SignIn.OpenedSession> { signIn(link.token) }
                    eventually { rows.waitingBehind(holder.get()) shouldBe 1 }
                    release.countDown()
                    first.get()
                    shouldThrow<ExecutionException> { second.get(WAIT_SECONDS, TimeUnit.SECONDS) }
                }

            // then
            (failure.cause as Unauthenticated).code.key shouldBe "identity.link.invalid"
        }
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `a sign-in link works for 15 minutes`() {
            // given
            val link = signedIn.aLiveLink(people.aPerson())

            // when
            clock.advance(Duration.ofMinutes(15) - Duration.ofSeconds(1))
            val opened = signIn(link.token)

            // then
            sessions.active(opened.token.hash()).shouldNotBeNull()
        }

        @Test
        fun `a sign-in link is refused once 15 minutes have passed`() {
            // given
            val link = signedIn.aLiveLink(people.aPerson())
            clock.advance(Duration.ofMinutes(15))

            refusedWith(link.token)
        }

        @Test
        fun `an invite link works for 7 days`() {
            // given
            val link = signedIn.aLiveLink(people.aPerson(), LinkPurpose.INVITE)

            // when
            clock.advance(Duration.ofDays(7) - Duration.ofSeconds(1))
            val opened = signIn(link.token)

            // then
            sessions.active(opened.token.hash()).shouldNotBeNull()
        }

        @Test
        fun `an invite link is refused once 7 days have passed`() {
            // given
            val link = signedIn.aLiveLink(people.aPerson(), LinkPurpose.INVITE)
            clock.advance(Duration.ofDays(7))

            refusedWith(link.token)
        }
    }

    private fun signIn(
        token: Token,
        userAgent: String = "lume-test",
    ): SignIn.OpenedSession = send(SignIn.Command(token, userAgent), by = AnonymousActor)

    private fun refusedWith(token: Token) {
        // when
        val refused = shouldThrow<Unauthenticated> { signIn(token) }

        // then
        refused.code.key shouldBe "identity.link.invalid"
    }

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
