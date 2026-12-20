package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import java.net.URLEncoder
import java.time.Duration
import java.util.UUID
import kotlin.text.Charsets.UTF_8

@Import(IdentityFixtures::class)
class AuthorizationWebTest(
    client: RestTestClient,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val agents: AgentBuilder,
) : WebTest(client) {
    @Nested
    inner class `Getting an authorization` {
        @Test
        fun `answers 200 with the client, the redirect URI's host and when it expires`() {
            // given
            val agent = agents.aClient(OAuthClientKind.METADATA_DOCUMENT)
            val authorization = agents.aPendingAuthorization(agent).authorization

            // when
            val response = get(authorization.id.value.toString())

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.id")
                .isEqualTo(authorization.id.value.toString())
                .jsonPath("$.clientName")
                .isEqualTo("Test agent")
                .jsonPath("$.clientId")
                .isEqualTo(agent.clientId.value)
                .jsonPath("$.clientKind")
                .isEqualTo("metadata-document")
                .jsonPath("$.redirectHost")
                .isEqualTo("agent.example")
                .jsonPath("$.expiresAt")
                .isEqualTo(authorization.expiresAt.toString())
        }

        @Test
        fun `names a registered client's kind as registered`() {
            // given
            val authorization = aPending()

            // when
            val response = get(authorization.id.value.toString())

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.clientKind")
                .isEqualTo("registered")
        }

        @Test
        fun `answers 401 without a session`() {
            // when
            val response =
                client.get().uri(AUTHORIZATION, aPending().id.value).exchange()

            // then
            response
                .expectStatus()
                .isUnauthorized
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("auth.required")
        }

        @Test
        fun `answers 404 for an unknown authorization, and for an id that isn't a UUID`() {
            get(UUID.randomUUID().toString()).isRefused(404, "identity.authorization.not_found")
            get("not-a-uuid").isRefused(404, "identity.authorization.not_found")
        }

        @Test
        fun `answers 422 for one already answered`() {
            // given
            val authorization = aPending()
            deny(authorization.id.value.toString()).expectStatus().isOk

            // then
            get(authorization.id.value.toString())
                .isRefused(422, "identity.authorization.answered")
        }
    }

    @Nested
    inner class `Denying an authorization` {
        @Test
        fun `answers 200 with the redirect URI, access_denied, its state and iss`() {
            // given
            val authorization =
                agents.aPendingAuthorization(agents.aClient(), state = "xyz").authorization

            // when
            val response = deny(authorization.id.value.toString())

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.redirectTo")
                .isEqualTo(
                    "https://agent.example/callback?error=access_denied&state=xyz&iss=" +
                        URLEncoder.encode(ISSUER, UTF_8),
                )
        }

        @Test
        fun `answers 401 without a session`() {
            // when
            val response =
                client.post().uri("$AUTHORIZATION/denial", aPending().id.value).exchange()

            // then
            response.expectStatus().isUnauthorized
        }

        @Test
        fun `answers 404 for an unknown authorization, and for an id that isn't a UUID`() {
            deny(UUID.randomUUID().toString()).isRefused(404, "identity.authorization.not_found")
            deny("not-a-uuid").isRefused(404, "identity.authorization.not_found")
        }

        @Test
        fun `answers 422 for one already answered`() {
            // given
            val authorization = aPending()
            deny(authorization.id.value.toString()).expectStatus().isOk

            // then
            deny(authorization.id.value.toString())
                .isRefused(422, "identity.authorization.answered")
        }
    }

    @Nested
    @Isolated
    inner class `After its 10 minutes` {
        @Test
        fun `getting it answers 422 expired`() {
            // given
            val authorization = aPending()
            clock.advance(Duration.ofMinutes(10))

            // then
            get(authorization.id.value.toString())
                .isRefused(422, "identity.authorization.expired")
        }

        @Test
        fun `denying it answers 422 expired`() {
            // given
            val authorization = aPending()
            clock.advance(Duration.ofMinutes(10))

            // then
            deny(authorization.id.value.toString())
                .isRefused(422, "identity.authorization.expired")
        }
    }

    private fun aPending(): Authorization =
        agents.aPendingAuthorization(agents.aClient()).authorization

    private fun get(id: String) =
        client
            .get()
            .uri(AUTHORIZATION, id)
            .headers(signedIn.signedIn(people.aPerson()))
            .exchange()

    private fun deny(id: String) =
        client
            .post()
            .uri("$AUTHORIZATION/denial", id)
            .headers(signedIn.signedIn(people.aPerson()))
            .exchange()

    private fun RestTestClient.ResponseSpec.isRefused(
        status: Int,
        code: String,
    ) = expectStatus()
        .isEqualTo(status)
        .expectBody()
        .jsonPath("$.code")
        .isEqualTo(code)

    private companion object {
        const val AUTHORIZATION = "/identity/authorizations/{id}"
        const val ISSUER = "https://api.lumeserve.test"
    }
}
