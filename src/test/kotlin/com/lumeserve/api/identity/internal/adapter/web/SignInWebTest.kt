package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.adapter.security.SessionCookie
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.net.Socket
import java.time.Duration

@Import(IdentityFixtures::class)
class SignInWebTest(
    client: RestTestClient,
    @LocalServerPort private val port: Int,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
) : WebTest(client) {
    @Test
    fun `answers 204 and sets the session cookie, host-only, for 30 days`() {
        // given
        val link = signedIn.aLiveLink(people.aPerson())

        // when
        val response = signIn(link.token.value)

        // then
        val cookie =
            response
                .expectStatus()
                .isNoContent
                .returnResult()
                .responseHeaders
                .getFirst(HttpHeaders.SET_COOKIE)
                .shouldNotBeNull()
        cookie shouldContain Regex("^lume_session=[A-Za-z0-9_-]{43}; ")
        cookie shouldContain "Path=/"
        cookie shouldContain "Max-Age=2592000"
        cookie shouldContain "Secure"
        cookie shouldContain "HttpOnly"
        cookie shouldContain "SameSite=Lax"
        cookie shouldNotContain "Domain="
    }

    @Test
    fun `keeps the request's user agent on the session`() {
        // given
        val link = signedIn.aLiveLink(people.aPerson())

        // when
        val response = signIn(link.token.value, userAgent = "Safari on an iPad")

        // then
        signedIn.sessionOf(tokenFrom(response)).userAgent shouldBe "Safari on an iPad"
    }

    @Test
    fun `keeps an empty user agent when the request sends none`() {
        // given
        val link = signedIn.aLiveLink(people.aPerson())
        val body = """{"token": "${link.token.value}"}"""

        // when
        val answer =
            Socket("localhost", port).use { socket ->
                socket.getOutputStream().write(
                    (
                        "POST /identity/sessions HTTP/1.1\r\nHost: localhost\r\n" +
                            "Content-Type: application/json\r\nContent-Length: ${body.length}\r\n" +
                            "Connection: close\r\n\r\n$body"
                    ).toByteArray(),
                )
                socket.getInputStream().readAllBytes().decodeToString()
            }

        // then
        answer shouldStartWith "HTTP/1.1 204"
        val token = answer.substringAfter("${SessionCookie.NAME}=").substringBefore(";")
        signedIn.sessionOf(Token(token)).userAgent shouldBe ""
    }

    @Test
    fun `ends the session the browser was signed in with`() {
        // given
        val person = people.aPerson()
        val before = signedIn.signIn(person)
        val link = signedIn.aLiveLink(person)

        // when
        val response =
            client
                .post()
                .uri("/identity/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(SessionBuilder.withCookie(before))
                .body("""{"token": "${link.token.value}"}""")
                .exchange()

        // then
        response.expectStatus().isNoContent
        signedIn.sessionOf(before).endedAt.shouldNotBeNull()
    }

    @Test
    fun `answers 401 for a used link`() {
        // given
        val link = signedIn.aLiveLink(people.aPerson())
        signIn(link.token.value).expectStatus().isNoContent

        // when
        val response = signIn(link.token.value)

        // then
        response.expectStatus().isUnauthorized.expectBody().jsonPath("$.code").isEqualTo(
            "identity.link.invalid",
        )
    }

    @Test
    fun `answers 401 for a token that isn't one`() {
        // when
        val response = signIn("not-a-token")

        // then
        response.expectStatus().isUnauthorized.expectBody().jsonPath("$.code").isEqualTo(
            "identity.link.invalid",
        )
    }

    @Nested
    @Isolated
    inner class `When the hourly touch is due` {
        @Test
        fun `answers only the new session's cookie`() {
            // given
            val person = people.aPerson()
            val before = signedIn.signIn(person)
            clock.advance(Duration.ofHours(1))
            val link = signedIn.aLiveLink(person)

            // when
            val response =
                client
                    .post()
                    .uri("/identity/sessions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(SessionBuilder.withCookie(before))
                    .body("""{"token": "${link.token.value}"}""")
                    .exchange()

            // then
            val cookies =
                response
                    .expectStatus()
                    .isNoContent
                    .returnResult()
                    .responseHeaders[HttpHeaders.SET_COOKIE]
            cookies.shouldNotBeNull().shouldHaveSize(1).single() shouldNotContain before.value
        }
    }

    private fun tokenFrom(response: RestTestClient.ResponseSpec): Token {
        val cookie = response.returnResult().responseHeaders.getFirst(HttpHeaders.SET_COOKIE)
        return Token(cookie.shouldNotBeNull().substringAfter("=").substringBefore(";"))
    }

    private fun signIn(
        token: String,
        userAgent: String? = null,
    ): RestTestClient.ResponseSpec =
        client
            .post()
            .uri("/identity/sessions")
            .contentType(MediaType.APPLICATION_JSON)
            .headers { headers -> userAgent?.let { headers.set(HttpHeaders.USER_AGENT, it) } }
            .body("""{"token": "$token"}""")
            .exchange()
}
