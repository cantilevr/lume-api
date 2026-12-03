package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.testing.WebTest
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient

@Import(IdentityFixtures::class)
class SignInWebTest(
    client: RestTestClient,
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
        val cookie = response.returnResult().responseHeaders.getFirst(HttpHeaders.SET_COOKIE)
        val token = Token(cookie.shouldNotBeNull().substringAfter("=").substringBefore(";"))
        signedIn.sessionOf(token).userAgent shouldBe "Safari on an iPad"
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
