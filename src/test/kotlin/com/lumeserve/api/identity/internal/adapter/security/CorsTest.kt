package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.testing.AdminCallController
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody

@Import(IdentityFixtures::class, CallController::class, AdminCallController::class)
class CorsTest(
    client: RestTestClient,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
) : WebTest(client) {
    @Nested
    inner class `From Console's origin` {
        @ParameterizedTest
        @ValueSource(strings = ["GET", "POST", "PUT", "PATCH", "DELETE"])
        fun `a preflight is allowed with credentials, Content-Type and Idempotency-Key`(
            method: String,
        ) {
            // when
            val response = preflight(PATH, CONSOLE, method)

            // then
            response.expectStatus().isOk
            response
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, CONSOLE)
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true")
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "600")
                .expectHeader()
                .value(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS) { it shouldContain method }
                .expectHeader()
                .value(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS) {
                    it.lowercase() shouldContain "content-type"
                    it.lowercase() shouldContain "idempotency-key"
                }
        }

        @Test
        fun `a request sends the session cookie, and reads Lume-Trace-Id and Retry-After`() {
            // given
            val token = signedIn.signIn(people.aPerson())

            // when
            val response =
                client
                    .get()
                    .uri(PATH)
                    .header(HttpHeaders.ORIGIN, CONSOLE)
                    .headers(SessionBuilder.withCookie(token))
                    .exchange()

            // then
            response
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, CONSOLE)
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true")
                .expectHeader()
                .value(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS) {
                    it shouldContain "Lume-Trace-Id"
                    it shouldContain HttpHeaders.RETRY_AFTER
                }
            val seen =
                response
                    .expectBody<CallSeen>()
                    .returnResult()
                    .responseBody
                    .shouldNotBeNull()
            seen.actor shouldContain "PersonActor"
        }

        @Test
        fun `admin allows no origin, Console's included`() {
            // when
            val response = preflight(AdminCallController.PATH, CONSOLE, "GET")

            // then
            response.expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)
        }
    }

    @Nested
    inner class `From any other origin` {
        @Test
        fun `a preflight is refused`() {
            // when
            val response = preflight(PATH, ELSEWHERE, "POST")

            // then
            response.refusedCors()
        }

        @Test
        fun `a request is refused`() {
            // when
            val response =
                client
                    .get()
                    .uri(PATH)
                    .header(HttpHeaders.ORIGIN, ELSEWHERE)
                    .exchange()

            // then
            response.refusedCors()
        }
    }

    private fun preflight(
        path: String,
        origin: String,
        method: String,
    ): RestTestClient.ResponseSpec =
        client
            .options()
            .uri(path)
            .header(HttpHeaders.ORIGIN, origin)
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type, idempotency-key")
            .exchange()

    private fun RestTestClient.ResponseSpec.refusedCors() {
        expectStatus().isEqualTo(HttpStatus.FORBIDDEN)
        expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)
    }

    private companion object {
        const val PATH = "/fixture/call"
        const val CONSOLE = "https://app.lumeserve.test"
        const val ELSEWHERE = "https://elsewhere.test"
    }
}
