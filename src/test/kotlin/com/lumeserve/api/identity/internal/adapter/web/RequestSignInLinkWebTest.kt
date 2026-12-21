package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.PersonBuilder.Companion.randomEmail
import com.lumeserve.api.identity.testing.RequestedLinks
import com.lumeserve.api.platform.testing.WebTest
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

@Import(IdentityFixtures::class)
class RequestSignInLinkWebTest(
    client: RestTestClient,
    private val people: PersonBuilder,
    private val requested: RequestedLinks,
) : WebTest(client) {
    @Test
    fun `answers 202 for a person's email, in any case`() {
        // given
        val person = people.aPerson()

        // when
        val response = request("""{"email": "  ${person.person.email.value.uppercase()} "}""")

        // then
        response.expectStatus().isAccepted
    }

    @Test
    fun `answers 202 with the authorization it was asked from, and carries it on`() {
        // given
        val person = people.aPerson()
        val authorization = UUID.randomUUID()

        // when
        val response =
            request(
                """{"email": "${person.person.email.value}", "authorization": "$authorization"}""",
            )

        // then
        response.expectStatus().isAccepted
        requested.latestFor(person.person.id).shouldNotBeNull().authorization shouldBe
            authorization
    }

    @Test
    fun `answers 400 for an authorization that isn't a UUID, naming the field`() {
        // given
        val person = people.aPerson()

        // when
        val response =
            request("""{"email": "${person.person.email.value}", "authorization": "pending"}""")

        // then
        response
            .expectStatus()
            .isBadRequest
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.malformed")
            .jsonPath("$.errors[0].field")
            .isEqualTo("authorization")
            .jsonPath("$.errors[0].code")
            .isEqualTo("request.field.malformed")
    }

    @Test
    fun `answers 422 for an invalid email, naming the field`() {
        // when
        val response = request("""{"email": "not-an-address"}""")

        // then
        response
            .expectStatus()
            .isEqualTo(422)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.invalid")
            .jsonPath("$.errors[0].field")
            .isEqualTo("email")
            .jsonPath("$.errors[0].code")
            .isEqualTo("email.invalid")
    }

    @Test
    fun `answers 422 for an email no person has, naming the field`() {
        // when
        val response = request("""{"email": "${randomEmail().value}"}""")

        // then
        response
            .expectStatus()
            .isEqualTo(422)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.invalid")
            .jsonPath("$.errors[0].field")
            .isEqualTo("email")
            .jsonPath("$.errors[0].code")
            .isEqualTo("identity.email.unknown")
    }

    @Test
    fun `answers 429 with Retry-After when asked again within the minute`() {
        // given
        val body = """{"email": "${people.aPerson().person.email.value}"}"""
        request(body).expectStatus().isAccepted

        // when
        val response = request(body)

        // then
        val result =
            response
                .expectStatus()
                .isEqualTo(429)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("identity.link.too_soon")
                .returnResult()
        result.responseHeaders.getFirst(HttpHeaders.RETRY_AFTER) shouldBe "60"
    }

    private fun request(body: String): RestTestClient.ResponseSpec =
        client
            .post()
            .uri("/identity/sign-in-links")
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
}
