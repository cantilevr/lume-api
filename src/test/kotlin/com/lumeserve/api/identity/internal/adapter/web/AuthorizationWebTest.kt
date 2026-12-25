package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.net.URLEncoder
import java.time.Clock
import java.util.UUID
import kotlin.text.Charsets.UTF_8

@Import(IdentityFixtures::class)
class AuthorizationWebTest(
    client: RestTestClient,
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
        fun `answers 404 for an unknown authorization`() {
            get(UUID.randomUUID().toString()).isRefused(404, "identity.authorization.not_found")
        }

        @Test
        fun `answers 400 for an id that isn't a UUID, naming it`() {
            get("not-a-uuid").isMalformed("id")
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
        fun `answers 404 for an unknown authorization`() {
            deny(UUID.randomUUID().toString()).isRefused(404, "identity.authorization.not_found")
        }

        @Test
        fun `answers 400 for an id that isn't a UUID, naming it`() {
            deny("not-a-uuid").isMalformed("id")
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
    inner class `Allowing an authorization` {
        private val account = AccountId(UUID.randomUUID())

        @Test
        fun `answers 201 with the redirect URI, a code, its state and iss`() {
            // given
            val owner = people.anOwner(account)
            val authorization =
                agents.aPendingAuthorization(agents.aClient(), state = "xyz").authorization

            // when
            val response = allow(owner, authorization.id.value.toString())

            // then
            val iss = URLEncoder.encode(ISSUER, UTF_8)
            response.expectStatus().isCreated.redirectTo() shouldMatch
                Regex(
                    Regex.escape("https://agent.example/callback?code=") +
                        "[A-Za-z0-9_-]{43}" + Regex.escape("&state=xyz&iss=$iss"),
                )
        }

        @Test
        fun `answers 401 without a session`() {
            // when
            val response =
                client
                    .post()
                    .uri(AGENTS, account.value)
                    .headers { it.set("Idempotency-Key", aKey()) }
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"authorization": "${aPending().id.value}"}""")
                    .exchange()

            // then
            response.expectStatus().isUnauthorized
        }

        @Test
        fun `answers 403 to someone who isn't an owner there`() {
            allow(people.aPerson(), aPending().id.value.toString()).expectStatus().isForbidden
        }

        @Test
        fun `answers 404 for an unknown authorization`() {
            val owner = people.anOwner(account)
            allow(owner, UUID.randomUUID().toString())
                .isRefused(404, "identity.authorization.not_found")
        }

        @Test
        fun `answers 400 for an authorization that isn't a UUID, naming the field`() {
            allow(people.anOwner(account), "not-a-uuid").isMalformed("authorization")
        }

        private fun allow(
            person: TestPerson,
            authorization: String,
            key: String = aKey(),
        ) = client
            .post()
            .uri(AGENTS, account.value)
            .headers(signedIn.signedIn(person))
            .headers { it.set("Idempotency-Key", key) }
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"authorization": "$authorization"}""")
            .exchange()

        private fun RestTestClient.ResponseSpec.redirectTo(): String =
            checkNotNull(expectBody(RedirectResponse::class.java).returnResult().responseBody)
                .redirectTo

        private fun aKey() = CommandId.new(Clock.systemUTC()).value.toString()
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

    private fun RestTestClient.ResponseSpec.isMalformed(field: String) =
        isRefused(400, "request.malformed")
            .jsonPath("$.errors[0].field")
            .isEqualTo(field)
            .jsonPath("$.errors[0].code")
            .isEqualTo("request.field.malformed")

    private companion object {
        const val AUTHORIZATION = "/identity/authorizations/{id}"
        const val AGENTS = "/accounts/{accountId}/identity/agents"
        const val ISSUER = "https://api.lumeserve.test"
    }
}
