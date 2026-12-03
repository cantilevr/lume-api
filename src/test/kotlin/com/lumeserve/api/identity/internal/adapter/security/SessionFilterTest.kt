package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.AdminCallController
import com.lumeserve.api.identity.testing.AdminKey
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody
import java.time.Duration
import java.util.function.Consumer

@Import(IdentityFixtures::class, CallController::class, AdminCallController::class)
class SessionFilterTest(
    client: RestTestClient,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
) : WebTest(client) {
    @Nested
    inner class Credentials {
        @Test
        fun `the session cookie makes the caller its person`() {
            // given
            val person = people.aPerson()
            val token = signedIn.signIn(person)

            // when
            val response = call(SessionBuilder.withCookie(token))

            // then
            response.seenActor() shouldBe actorOf(token).toString()
        }

        @Test
        fun `a bearer token makes the caller its person`() {
            // given
            val token = signedIn.signIn(people.aPerson())

            // when
            val response = call(bearer(token))

            // then
            response.seenActor() shouldBe actorOf(token).toString()
        }

        @Test
        fun `a bearer token is read whatever the scheme's case`() {
            // given
            val token = signedIn.signIn(people.aPerson())

            // when
            val response = call { it.set(HttpHeaders.AUTHORIZATION, "bearer ${token.value}") }

            // then
            response.seenActor() shouldBe actorOf(token).toString()
        }

        @Test
        fun `a cookie no session has is refused with auth required, and cleared`() {
            // when
            val response = call(SessionBuilder.withCookie(Token.generate()))

            // then
            response.refused()
            val cleared = response.setCookie().shouldNotBeNull()
            cleared shouldContain "${SessionCookie.NAME}=;"
            cleared shouldContain "Max-Age=0"
        }

        @Test
        fun `a bearer token no session has is refused, and sets no cookie`() {
            // when
            val response = call(bearer(Token.generate()))

            // then
            response.refused()
            response.setCookie().shouldBeNull()
        }

        @Test
        fun `a cookie that isn't a token is refused with auth required`() {
            // when
            val response = call { it.add(HttpHeaders.COOKIE, "${SessionCookie.NAME}=nonsense") }

            // then
            response.refused()
        }

        @Test
        fun `a session is ignored on admin, which takes only the key`() {
            // given
            val token = signedIn.signIn(people.aPerson())

            // when
            val response =
                client
                    .get()
                    .uri(AdminCallController.PATH)
                    .headers(SessionBuilder.withCookie(token))
                    .headers { it.set(AdminKey.HEADER, AdminKey.VALUE) }
                    .exchange()

            // then
            response.seenActor() shouldBe AdminActor.toString()
        }
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `a session in use is recorded at most once an hour, refreshing its cookie`() {
            // given
            val token = signedIn.signIn(people.aPerson())
            val signedInAt = clock.now()

            // when
            clock.advance(Duration.ofMinutes(59))
            val within = call(SessionBuilder.withCookie(token))
            clock.advance(Duration.ofMinutes(1))
            val after = call(SessionBuilder.withCookie(token))

            // then
            within.setCookie().shouldBeNull()
            val refreshed = after.setCookie().shouldNotBeNull()
            refreshed shouldContain "${SessionCookie.NAME}=${token.value};"
            refreshed shouldContain "Max-Age=2592000"
            signedIn.sessionOf(token).lastUsedAt shouldBe signedInAt + Duration.ofHours(1)
        }

        @Test
        fun `a bearer request records the use without setting a cookie`() {
            // given
            val token = signedIn.signIn(people.aPerson())

            // when
            clock.advance(Duration.ofHours(1))
            val response = call(bearer(token))

            // then
            response.setCookie().shouldBeNull()
            signedIn.sessionOf(token).lastUsedAt shouldBe clock.now()
        }

        @Test
        fun `a session unused for 30 days has ended`() {
            // given
            val token = signedIn.signIn(people.aPerson())

            // when
            clock.advance(Duration.ofDays(30))
            val response = call(SessionBuilder.withCookie(token))

            // then
            response.refused()
        }

        @Test
        fun `a session used within 30 days stays`() {
            // given
            val token = signedIn.signIn(people.aPerson())
            clock.advance(Duration.ofDays(20))
            call(SessionBuilder.withCookie(token)).expectStatus().isOk

            // when
            clock.advance(Duration.ofDays(20))
            val response = call(SessionBuilder.withCookie(token))

            // then
            response.seenActor() shouldBe actorOf(token).toString()
        }
    }

    private fun call(headers: Consumer<HttpHeaders>): RestTestClient.ResponseSpec =
        client
            .get()
            .uri(PATH)
            .headers(headers)
            .exchange()

    private fun bearer(token: Token): Consumer<HttpHeaders> =
        Consumer { it.set(HttpHeaders.AUTHORIZATION, "Bearer ${token.value}") }

    private fun actorOf(token: Token): PersonActor {
        val session = signedIn.sessionOf(token)
        return PersonActor(session.person, session.id)
    }

    private fun RestTestClient.ResponseSpec.seenActor(): String? =
        expectStatus()
            .isOk
            .expectBody<CallSeen>()
            .returnResult()
            .responseBody
            ?.actor

    private fun RestTestClient.ResponseSpec.setCookie(): String? =
        returnResult().responseHeaders.getFirst(HttpHeaders.SET_COOKIE)

    private fun RestTestClient.ResponseSpec.refused() {
        expectStatus()
            .isUnauthorized
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("auth.required")
    }

    private companion object {
        const val PATH = "/fixture/call"
    }
}
