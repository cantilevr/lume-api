package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.LinkPurpose
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.LinkRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.PersonBuilder.Companion.randomEmail
import com.lumeserve.api.identity.testing.RequestedLinks
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.notification.testing.FakeEmailSender
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.MagicLinkId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Import(IdentityFixtures::class)
class RequestSignInLinkTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val identity: IdentityApi,
    private val people: PersonBuilder,
    private val requested: RequestedLinks,
    private val emails: FakeEmailSender,
    private val links: LinkRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `A known email` {
        @Test
        fun `requests a sign-in link, outside any account, and emails it`() {
            // given
            val person = people.aPerson()

            // when
            request(person)

            // then
            val event = requested.latestFor(person.person.id).shouldNotBeNull()
            event.purpose shouldBe LinkPurpose.SIGN_IN
            event.account.shouldBeNull()
            event.authorization.shouldBeNull()
            eventually { emails.sentTo(person.person.email) shouldHaveSize 1 }
        }

        @Test
        fun `carries the authorization it was asked from into its email's link`() {
            // given
            val person = people.aPerson()
            val authorization = UUID.randomUUID()

            // when
            request(person, AuthorizationId(authorization))

            // then
            requested.latestFor(person.person.id).shouldNotBeNull().authorization shouldBe
                authorization
            eventually {
                emails.sentTo(person.person.email).single().text shouldContain
                    "/sign-in?authorization=$authorization#token="
            }
        }

        @Test
        fun `cancels the person's open invite link`() {
            // given
            val person = people.aPerson()
            val invite = people.aRequestedLink(person, LinkPurpose.INVITE)

            // when
            request(person)

            // then
            identity.issueLink(invite).shouldBeNull()
        }

        @Test
        fun `isn't held back by an invite link asked for this minute`() {
            // given
            val person = people.aPerson()
            people.aRequestedLink(person, LinkPurpose.INVITE)

            // when
            request(person)

            // then
            requested.latestFor(person.person.id).shouldNotBeNull().purpose shouldBe
                LinkPurpose.SIGN_IN
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `when no person has the email`() {
            // given
            val email = randomEmail()

            // when
            val refusal =
                shouldThrow<Invalid> {
                    send(
                        RequestSignInLink.Command(email, null),
                        by = AnonymousActor,
                    )
                }

            // then
            refusal.errors shouldContainExactly
                listOf(FieldError("email", ErrorCode("identity.email.unknown")))
        }

        @Test
        fun `when a sign-in link was asked for under a minute ago, and requests nothing`() {
            // given
            val person = people.aPerson()
            request(person)
            val first = requestedLink(person)

            // when
            val refusal = shouldThrow<TryLater> { request(person) }

            // then
            refusal.code shouldBe ErrorCode("identity.link.too_soon")
            requestedLink(person) shouldBe first
        }

        @Test
        fun `as too soon when it waited for a request for the same email`() {
            // given
            val person = people.aPerson()
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val pool = Executors.newFixedThreadPool(2)
            val holder = AtomicInteger()
            val first =
                pool.submit { links.requestingHeld(person.person.email, held, release, holder) }
            held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

            // when
            val second = pool.submit { request(person) }
            eventually { links.waitingBehind(holder.get()) shouldBe 1 }
            release.countDown()
            first.get()
            val failure =
                shouldThrow<ExecutionException> { second.get(WAIT_SECONDS, TimeUnit.SECONDS) }
            pool.close()

            // then
            (failure.cause as TryLater).code shouldBe ErrorCode("identity.link.too_soon")
            requested.allFor(person.person.id) shouldHaveSize 1
        }
    }

    @Nested
    @Isolated
    inner class `As the minute passes` {
        @Test
        fun `refuses with the seconds left`() {
            // given
            val person = people.aPerson()
            request(person)
            clock.advance(Duration.ofSeconds(20))

            // when
            val refusal = shouldThrow<TryLater> { request(person) }

            // then
            refusal.retryAfter shouldBe Duration.ofSeconds(40)
            refusal.params shouldBe mapOf("retryAfter" to 40L)
        }

        @Test
        fun `requests a new link once the minute is up, cancelling the earlier one`() {
            // given
            val person = people.aPerson()
            request(person)
            val first = requestedLink(person)
            clock.advance(Duration.ofMinutes(1))

            // when
            request(person)

            // then
            val second = requestedLink(person)
            second shouldNotBe first
            identity.issueLink(first).shouldBeNull()
            identity.issueLink(second).shouldNotBeNull()
        }
    }

    private fun request(
        person: TestPerson,
        authorization: AuthorizationId? = null,
    ) = send(RequestSignInLink.Command(person.person.email, authorization), by = AnonymousActor)

    private fun requestedLink(person: TestPerson): MagicLinkId =
        requested.latestFor(person.person.id).shouldNotBeNull().link

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
