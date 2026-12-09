package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.testing.AdminCallController
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.observability.TraceIdFilter
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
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
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET,POST,PUT,PATCH,DELETE")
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
                    it shouldContain TraceIdFilter.HEADER
                    it shouldContain HttpHeaders.RETRY_AFTER
                }
            val seen =
                response
                    .expectBody<CallSeen>()
                    .returnResult()
                    .responseBody
                    .shouldNotBeNull()
            val session = signedIn.sessionOf(token)
            seen.actor shouldBe PersonActor(session.person, session.id).toString()
        }

        @ParameterizedTest
        @ValueSource(strings = ["OPTIONS", "TRACE", "HEAD"])
        fun `a preflight for any other method is refused`(method: String) {
            // when
            val response = preflight(PATH, CONSOLE, method)

            // then
            response.refusedCors()
        }

        @ParameterizedTest
        @ValueSource(strings = ["lume-api-key", "lume-occurred-at", "authorization"])
        fun `a preflight sending any other header isn't allowed it`(header: String) {
            // when
            val response = preflight(PATH, CONSOLE, "POST", "content-type, $header")

            // then
            response
                .expectHeader()
                .value(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS) {
                    it.lowercase() shouldNotContain
                        header
                }
        }

        @Test
        fun `a preflight sending only other headers is refused`() {
            // when
            val response = preflight(PATH, CONSOLE, "POST", "lume-api-key")

            // then
            response.refusedCors()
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
        @ParameterizedTest
        @ValueSource(strings = [ELSEWHERE, OLD_CONSOLE])
        fun `a preflight is refused`(origin: String) {
            // when
            val response = preflight(PATH, origin, "POST")

            // then
            response.refusedCors()
        }

        @ParameterizedTest
        @ValueSource(strings = [ELSEWHERE, OLD_CONSOLE])
        fun `a request is refused`(origin: String) {
            // when
            val response =
                client
                    .get()
                    .uri(PATH)
                    .header(HttpHeaders.ORIGIN, origin)
                    .exchange()

            // then
            response.refusedCors()
        }
    }

    private fun preflight(
        path: String,
        origin: String,
        method: String,
        headers: String = "content-type, idempotency-key",
    ): RestTestClient.ResponseSpec =
        client
            .options()
            .uri(path)
            .header(HttpHeaders.ORIGIN, origin)
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, headers)
            .exchange()

    private fun RestTestClient.ResponseSpec.refusedCors() {
        expectStatus().isEqualTo(HttpStatus.FORBIDDEN)
        expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)
    }

    private companion object {
        const val PATH = "/fixture/call"
        const val CONSOLE = "https://console.lumeserve.test"
        const val ELSEWHERE = "https://elsewhere.test"
        const val OLD_CONSOLE = "https://app.lumeserve.test"
    }
}
