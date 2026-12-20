package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.CodeVerifier
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.AuthorizationRows
import com.lumeserve.api.identity.testing.ConnectionRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.Pkce
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.URLEncoder
import java.time.Duration
import java.util.UUID
import kotlin.text.Charsets.UTF_8

@Import(IdentityFixtures::class)
class ExchangeCodeWebTest(
    client: RestTestClient,
    private val json: JsonMapper,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val agents: AgentBuilder,
    private val authorizations: AuthorizationRows,
    private val connections: ConnectionRows,
) : WebTest(client) {
    private val account = AccountId(UUID.randomUUID())
    private val owner by lazy { people.anOwner(account) }
    private val agent by lazy { agents.aClient() }

    @Test
    fun `a code with its client, redirect URI and verifier answers both tokens, Bearer, 3600`() {
        // given
        val allowed = allow()

        // when
        val response = token(paramsOf(allowed))

        // then
        val body =
            response
                .expectStatus()
                .isOk
                .expectHeader()
                .valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
                .expectBody()
                .returnResult()
                .responseBody
        val answer = json.readTree(body)
        answer.propertyNames().toSet() shouldBe
            setOf("access_token", "token_type", "expires_in", "refresh_token")
        answer["access_token"].asString() shouldMatch Regex("lume_at_[A-Za-z0-9_-]{43}")
        answer["refresh_token"].asString() shouldMatch Regex("lume_rt_[A-Za-z0-9_-]{43}")
        answer["token_type"].asString() shouldBe "Bearer"
        answer["expires_in"].asLong() shouldBe 3600
    }

    @Test
    fun `takes a resource naming lume's MCP server`() {
        token(paramsOf(allow()) + ("resource" to "$ISSUER/mcp")).expectStatus().isOk
    }

    @Test
    fun `a code used twice is invalid_grant, and ends its connection`() {
        // given
        val allowed = allow()
        token(paramsOf(allowed)).expectStatus().isOk

        // when
        val again = token(paramsOf(allowed))

        // then
        again.isOAuthError(400, "invalid_grant")
        connections.find(account, allowed.connection).shouldNotBeNull().endReason shouldBe
            ConnectionEndReason.REFRESH_REUSED
    }

    @Test
    fun `an unknown client_id is 401 invalid_client`() {
        token(paramsOf(allow()) + ("client_id" to "lume-client-${UUID.randomUUID()}"))
            .isOAuthError(401, "invalid_client")
    }

    @Test
    fun `another known client's code is invalid_grant`() {
        token(paramsOf(allow()) + ("client_id" to agents.aClient().clientId.value))
            .isOAuthError(400, "invalid_grant")
    }

    @Test
    fun `a verifier that doesn't meet the challenge is invalid_grant`() {
        token(paramsOf(allow()) + ("code_verifier" to Pkce.aVerifier().value))
            .isOAuthError(400, "invalid_grant")
    }

    @Test
    fun `a redirect URI that doesn't match is invalid_grant`() {
        token(paramsOf(allow()) + ("redirect_uri" to "$CALLBACK?other=1"))
            .isOAuthError(400, "invalid_grant")
    }

    @Test
    fun `a code that isn't a token's form is invalid_grant`() {
        token(paramsOf(allow()) + ("code" to "not-a-code")).isOAuthError(400, "invalid_grant")
    }

    @Test
    fun `a resource naming another server is invalid_target`() {
        token(paramsOf(allow()) + ("resource" to "https://other.example/mcp"))
            .isOAuthError(400, "invalid_target")
    }

    @Test
    fun `any grant type but authorization_code is unsupported_grant_type, refresh_token too`() {
        for (grantType in listOf("refresh_token", "password", "client_credentials")) {
            token(paramsOf(allow()) + ("grant_type" to grantType))
                .isOAuthError(400, "unsupported_grant_type")
        }
    }

    @Test
    fun `a parameter sent twice is invalid_request, naming it`() {
        // given
        val form = formOf(paramsOf(allow())) + "&scope=a&scope=b"

        // when
        val response = post(form)

        // then
        response.isOAuthError(400, "invalid_request", "scope")
    }

    @Test
    fun `a missing or empty parameter is invalid_request, naming it`() {
        for (name in listOf("grant_type", "code", "redirect_uri", "client_id", "code_verifier")) {
            token(paramsOf(allow()) - name).isOAuthError(400, "invalid_request", name)
            token(paramsOf(allow()) + (name to "")).isOAuthError(400, "invalid_request", name)
        }
    }

    @Test
    fun `a parameter in the URL's query is invalid_request, naming it, and issues nothing`() {
        // given
        val allowed = allow()

        // when
        val response =
            client
                .post()
                .uri("$TOKEN?${formOf(paramsOf(allowed))}")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .exchange()

        // then
        response.isOAuthError(400, "invalid_request", "grant_type")
        token(paramsOf(allowed)).expectStatus().isOk
    }

    @Test
    fun `a missing parameter is invalid_request even beside a code that isn't a token's form`() {
        token(paramsOf(allow()) + ("code" to "not-a-code") - "client_id")
            .isOAuthError(400, "invalid_request", "client_id")
    }

    @Test
    fun `a verifier that isn't 43 to 128 of RFC 7636's characters is invalid_request`() {
        token(paramsOf(allow()) + ("code_verifier" to "too-short"))
            .isOAuthError(400, "invalid_request", "code_verifier")
    }

    @Test
    fun `a body that isn't form-encoded is invalid_request, for its missing grant_type`() {
        client
            .post()
            .uri(TOKEN)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"grant_type": "authorization_code"}""")
            .exchange()
            .isOAuthError(400, "invalid_request", "grant_type")
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `an expired code is invalid_grant`() {
            // given
            val allowed = allow()
            clock.advance(Duration.ofMinutes(1))

            // when / then
            token(paramsOf(allowed)).isOAuthError(400, "invalid_grant")
        }
    }

    private fun allow(): Allowed {
        val pending = agents.aPendingAuthorization(agent)
        val redirectTo =
            client
                .post()
                .uri("/accounts/{accountId}/identity/agents", account.value)
                .headers(signedIn.signedIn(owner))
                .headers { it.set("Idempotency-Key", CommandId.new(clock).value.toString()) }
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"authorization": "${pending.authorization.id.value}"}""")
                .exchange()
                .expectStatus()
                .isCreated
                .expectBody(RedirectResponse::class.java)
                .returnResult()
                .responseBody
                .shouldNotBeNull()
                .redirectTo
        val code =
            URI(redirectTo)
                .rawQuery
                .split("&")
                .first { it.startsWith("code=") }
                .removePrefix("code=")
        val connection =
            authorizations
                .findByCodeHash(Token(code).hash())
                .shouldNotBeNull()
                .approval
                .shouldNotBeNull()
                .connection
        return Allowed(connection, code, pending.verifier)
    }

    private fun paramsOf(allowed: Allowed): Map<String, String> =
        mapOf(
            "grant_type" to "authorization_code",
            "code" to allowed.code,
            "redirect_uri" to CALLBACK,
            "client_id" to agent.clientId.value,
            "code_verifier" to allowed.verifier.value,
        )

    private fun token(params: Map<String, String>) = post(formOf(params))

    private fun post(form: String) =
        client
            .post()
            .uri(TOKEN)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .exchange()

    private fun formOf(params: Map<String, String>) =
        params.entries.joinToString(
            "&",
        ) { (name, value) -> "$name=${URLEncoder.encode(value, UTF_8)}" }

    private fun RestTestClient.ResponseSpec.isOAuthError(
        status: Int,
        error: String,
        description: String? = null,
    ) {
        val body =
            expectStatus()
                .isEqualTo(status)
                .expectHeader()
                .valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
                .expectBody()
                .returnResult()
                .responseBody
        val answer = json.readTree(body)
        answer["error"].asString() shouldBe error
        answer["error_description"]?.asString() shouldBe description
    }

    private data class Allowed(
        val connection: ConnectionId,
        val code: String,
        val verifier: CodeVerifier,
    )

    private companion object {
        const val TOKEN = "/oauth/token"
        const val ISSUER = "https://api.lumeserve.test"
        const val CALLBACK = "https://agent.example/callback"
    }
}
