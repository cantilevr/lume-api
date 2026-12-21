package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.ConnectionRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestAgent
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.web.Http
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.json.JsonMapper
import java.net.URLEncoder
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID
import kotlin.text.Charsets.UTF_8

@Import(IdentityFixtures::class)
class RefreshTokensWebTest(
    client: RestTestClient,
    @LocalServerPort port: Int,
    private val json: JsonMapper,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val connections: ConnectionRows,
) : WebTest(client) {
    private val http = Http(port)
    private val account = AccountId(UUID.randomUUID())
    private val owner by lazy { people.anOwner(account) }

    @Test
    fun `a refresh token answers a new pair, Bearer, 3600`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val response = token(paramsOf(agent))

        // then
        response.statusCode() shouldBe 200
        response.headers().firstValue(HttpHeaders.CACHE_CONTROL).get() shouldBe "no-store"
        val answer = json.readTree(response.body())
        answer.propertyNames().toSet() shouldBe
            setOf("access_token", "token_type", "expires_in", "refresh_token")
        answer["access_token"].asString() shouldMatch Regex("lume_at_[A-Za-z0-9_-]{43}")
        answer["refresh_token"].asString() shouldMatch Regex("lume_rt_[A-Za-z0-9_-]{43}")
        answer["refresh_token"].asString() shouldNotBe agent.refresh.value
        answer["token_type"].asString() shouldBe "Bearer"
        answer["expires_in"].asLong() shouldBe 3600
    }

    @Test
    fun `takes a resource naming lume's MCP server`() {
        val agent = agents.aConnection(account, owner)
        token(paramsOf(agent) + ("resource" to "$ISSUER/mcp")).statusCode() shouldBe 200
    }

    @Test
    fun `a refresh token used twice in 10 seconds is invalid_grant, its connection staying`() {
        // given
        val agent = agents.aConnection(account, owner)
        token(paramsOf(agent)).statusCode() shouldBe 200

        // when
        val again = token(paramsOf(agent))

        // then
        again.isOAuthError(400, "invalid_grant")
        connections
            .find(account, agent.connection.id)
            .shouldNotBeNull()
            .endedAt
            .shouldBeNull()
    }

    @Test
    fun `an access token, or its secret sent as a refresh token, is invalid_grant`() {
        // given
        val agent = agents.aConnection(account, owner)
        val secret = agent.access.token.value

        // when
        val asRefresh =
            token(paramsOf(agent) + ("refresh_token" to "${OAuthTokenKind.REFRESH.prefix}$secret"))
        val asItself = token(paramsOf(agent) + ("refresh_token" to agent.access.value))

        // then
        asRefresh.isOAuthError(400, "invalid_grant")
        asItself.isOAuthError(400, "invalid_grant")
    }

    @Test
    fun `a refresh token that isn't a token's form is invalid_grant`() {
        val agent = agents.aConnection(account, owner)
        token(
            paramsOf(agent) + ("refresh_token" to "not-a-token"),
        ).isOAuthError(400, "invalid_grant")
    }

    @Test
    fun `an unknown client_id is 401 invalid_client`() {
        val agent = agents.aConnection(account, owner)
        token(paramsOf(agent) + ("client_id" to "lume-client-${UUID.randomUUID()}"))
            .isOAuthError(401, "invalid_client")
    }

    @Test
    fun `another known client's token is invalid_grant`() {
        val agent = agents.aConnection(account, owner)
        token(paramsOf(agent) + ("client_id" to agents.aClient().clientId.value))
            .isOAuthError(400, "invalid_grant")
    }

    @Test
    fun `a resource naming another server is invalid_target`() {
        val agent = agents.aConnection(account, owner)
        token(paramsOf(agent) + ("resource" to "https://other.example/mcp"))
            .isOAuthError(400, "invalid_target")
    }

    @Test
    fun `a missing or empty parameter is invalid_request, naming it`() {
        val agent = agents.aConnection(account, owner)
        for (name in listOf("refresh_token", "client_id")) {
            token(paramsOf(agent) - name).isOAuthError(400, "invalid_request", name)
            token(paramsOf(agent) + (name to "")).isOAuthError(400, "invalid_request", name)
        }
    }

    @Test
    fun `a person no longer in the account is invalid_grant, ending it as membership gone`() {
        // given
        val agent = agents.aConnection(account, owner)
        people.removeMembership(account, owner)

        // when
        val response = token(paramsOf(agent))

        // then
        response.isOAuthError(400, "invalid_grant")
        connections.find(account, agent.connection.id).shouldNotBeNull().endReason shouldBe
            ConnectionEndReason.MEMBERSHIP_GONE
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `a refresh token used again after 10 seconds is invalid_grant, ending it`() {
            // given
            val agent = agents.aConnection(account, owner)
            token(paramsOf(agent)).statusCode() shouldBe 200
            clock.advance(Duration.ofSeconds(10))

            // when
            val again = token(paramsOf(agent))

            // then
            again.isOAuthError(400, "invalid_grant")
            connections.find(account, agent.connection.id).shouldNotBeNull().endReason shouldBe
                ConnectionEndReason.REFRESH_REUSED
        }

        @Test
        fun `an expired refresh token is invalid_grant`() {
            // given
            val agent = agents.aConnection(account, owner)
            clock.advance(Duration.ofDays(30))

            // when / then
            token(paramsOf(agent)).isOAuthError(400, "invalid_grant")
        }
    }

    @Test
    fun `over 60 in an hour on one connection is 429, another's from its address passes`() {
        // given
        val agent = agents.aConnection(account, owner)
        val another = agents.aConnection(account, owner)
        var refresh = agent.refresh.value
        repeat(60) {
            val response = token(paramsOf(agent) + ("refresh_token" to refresh), LIMITED)
            response.statusCode() shouldBe 200
            refresh = json.readTree(response.body())["refresh_token"].asString()
        }

        // when
        val over = token(paramsOf(agent) + ("refresh_token" to refresh), LIMITED)
        val passed = token(paramsOf(another), LIMITED)

        // then
        over.statusCode() shouldBe 429
        over.body() shouldBe """{"error":"temporarily_unavailable"}"""
        (
            over
                .headers()
                .firstValue(HttpHeaders.RETRY_AFTER)
                .get()
                .toLong() > 0
        ) shouldBe true
        passed.statusCode() shouldBe 200
    }

    private fun paramsOf(agent: TestAgent): Map<String, String> =
        mapOf(
            "grant_type" to "refresh_token",
            "refresh_token" to agent.refresh.value,
            "client_id" to agent.client.clientId.value,
        )

    // Through plain HTTP: RestTestClient's client would wait out Retry-After and send it again.
    private fun token(
        params: Map<String, String>,
        address: String = ADDRESS,
    ): HttpResponse<String> =
        http.post(
            TOKEN,
            params.entries.joinToString(
                "&",
            ) { (name, value) -> "$name=${URLEncoder.encode(value, UTF_8)}" },
            type = "application/x-www-form-urlencoded",
            headers = mapOf(CF_CONNECTING_IP to address),
        )

    private fun HttpResponse<String>.isOAuthError(
        status: Int,
        error: String,
        description: String? = null,
    ) {
        statusCode() shouldBe status
        headers().firstValue(HttpHeaders.CACHE_CONTROL).get() shouldBe "no-store"
        val answer = json.readTree(body())
        answer["error"].asString() shouldBe error
        answer["error_description"]?.asString() shouldBe description
    }

    private companion object {
        const val TOKEN = "/oauth/token"
        const val ISSUER = "https://api.lumeserve.test"
        const val CF_CONNECTING_IP = "CF-Connecting-IP"
        const val ADDRESS = "203.0.113.7"
        const val LIMITED = "203.0.113.8"
    }
}
