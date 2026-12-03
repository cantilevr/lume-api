package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Duration

@Import(IdentityFixtures::class)
class SignOutWebTest(
    client: RestTestClient,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
) : WebTest(client) {
    @Test
    fun `answers 204 and clears the cookie`() {
        // given
        val person = people.aPerson()

        // when
        val response = signOut().headers(signedIn.signedIn(person)).exchange()

        // then
        val cookie =
            response
                .expectStatus()
                .isNoContent
                .returnResult()
                .responseHeaders
                .getFirst(HttpHeaders.SET_COOKIE)
                .shouldNotBeNull()
        cookie shouldContain Regex("^lume_session=; ")
        cookie shouldContain "Max-Age=0"
    }

    @Test
    fun `the cookie no longer works afterwards`() {
        // given
        val token = signedIn.signIn(people.aPerson())
        signOut()
            .headers(SessionBuilder.withCookie(token))
            .exchange()
            .expectStatus()
            .isNoContent

        // when
        val response = signOut().headers(SessionBuilder.withCookie(token)).exchange()

        // then
        response.expectStatus().isUnauthorized.expectBody().jsonPath("$.code").isEqualTo(
            "auth.required",
        )
    }

    @Test
    fun `answers 401 with no credentials`() {
        // when
        val response = signOut().exchange()

        // then
        response.expectStatus().isUnauthorized.expectBody().jsonPath("$.code").isEqualTo(
            "auth.required",
        )
    }

    @Nested
    @Isolated
    inner class `When the hourly touch is due` {
        @Test
        fun `answers only the cleared cookie`() {
            // given
            val token = signedIn.signIn(people.aPerson())
            clock.advance(Duration.ofHours(1))

            // when
            val response = signOut().headers(SessionBuilder.withCookie(token)).exchange()

            // then
            val cookies =
                response
                    .expectStatus()
                    .isNoContent
                    .returnResult()
                    .responseHeaders[HttpHeaders.SET_COOKIE]
            cookies.shouldNotBeNull().shouldHaveSize(1).single() shouldContain "Max-Age=0"
        }
    }

    private fun signOut(): RestTestClient.RequestHeadersSpec<*> =
        client.delete().uri("/identity/sessions/current")
}
