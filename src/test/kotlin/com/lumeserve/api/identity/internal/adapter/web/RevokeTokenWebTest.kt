package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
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
class RevokeTokenWebTest(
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
    fun `a live access token answers 200 with no body, and neither token works after`() {
        // given
        val agent = agents.aConnection(account, owner)
        mcp(agent).statusCode() shouldBe 200

        // when
        val response = revoke(paramsOf(agent, agent.access.value))

        // then
        response.isEmptyOk()
        isRevoked(agent)
        mcp(agent).statusCode() shouldBe 401
        refresh(agent).isInvalidGrant()
    }

    @Test
    fun `a live refresh token, with a hint, answers 200, and neither token works after`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val response =
            revoke(paramsOf(agent, agent.refresh.value) + ("token_type_hint" to "refresh_token"))

        // then
        response.isEmptyOk()
        isRevoked(agent)
        mcp(agent).statusCode() shouldBe 401
        refresh(agent).isInvalidGrant()
    }

    @Test
    fun `a rotated refresh token answers 200, leaving the connection`() {
        // given
        val agent = agents.aConnection(account, owner)
        refresh(agent).statusCode() shouldBe 200

        // when
        val response = revoke(paramsOf(agent, agent.refresh.value))

        // then
        response.isEmptyOk()
        isLive(agent)
    }

    @Test
    fun `an unknown token answers 200, leaving the connection`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val response = revoke(paramsOf(agent, "lume_at_${"A".repeat(43)}"))

        // then
        response.isEmptyOk()
        isLive(agent)
    }

    @Test
    fun `a token not of a token's form answers 200, leaving the connection`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val response = revoke(paramsOf(agent, "not-a-token"))

        // then
        response.isEmptyOk()
        isLive(agent)
    }

    @Test
    fun `a parameter in the URL's query is invalid_request, naming it`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val response =
            http.post(
                "$REVOKE?token=${URLEncoder.encode(agent.access.value, UTF_8)}",
                "client_id=${URLEncoder.encode(agent.client.clientId.value, UTF_8)}",
                type = "application/x-www-form-urlencoded",
                headers = mapOf(CF_CONNECTING_IP to ADDRESS),
            )

        // then
        response.isInvalidRequest("token")
        isLive(agent)
    }

    @Test
    fun `another known client's token answers 200, leaving the connection`() {
        // given
        val agent = agents.aConnection(account, owner)
        val other = agents.aClient().clientId.value

        // when
        val response = revoke(paramsOf(agent, agent.access.value) + ("client_id" to other))

        // then
        response.isEmptyOk()
        isLive(agent)
    }

    @Test
    fun `a missing token or client_id is invalid_request, naming it`() {
        val agent = agents.aConnection(account, owner)
        for (name in listOf("token", "client_id")) {
            revoke(paramsOf(agent, agent.access.value) - name).isInvalidRequest(name)
        }
        isLive(agent)
    }

    @Test
    fun `an empty token or client_id is invalid_request, naming it`() {
        val agent = agents.aConnection(account, owner)
        for (name in listOf("token", "client_id")) {
            revoke(paramsOf(agent, agent.access.value) + (name to "")).isInvalidRequest(name)
        }
        isLive(agent)
    }

    @Test
    fun `a token or client_id sent twice is invalid_request, naming it`() {
        val agent = agents.aConnection(account, owner)
        for (name in listOf("token", "client_id")) {
            val params = paramsOf(agent, agent.access.value)
            revoke(params, "&$name=${URLEncoder.encode(params.getValue(name), UTF_8)}")
                .isInvalidRequest(name)
        }
        isLive(agent)
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `an expired access token answers 200, leaving the connection`() {
            // given
            val agent = agents.aConnection(account, owner)
            clock.advance(Duration.ofHours(1))

            // when
            val response = revoke(paramsOf(agent, agent.access.value))

            // then
            response.isEmptyOk()
            isLive(agent)
        }
    }

    private fun isRevoked(agent: TestAgent) {
        connections.find(account, agent.connection.id).shouldNotBeNull().endReason shouldBe
            ConnectionEndReason.REVOKED
    }

    private fun isLive(agent: TestAgent) {
        connections
            .find(account, agent.connection.id)
            .shouldNotBeNull()
            .endedAt
            .shouldBeNull()
    }

    private fun paramsOf(
        agent: TestAgent,
        token: String,
    ): Map<String, String> = mapOf("token" to token, "client_id" to agent.client.clientId.value)

    private fun revoke(
        params: Map<String, String>,
        extra: String = "",
    ): HttpResponse<String> = form(REVOKE, params, extra)

    private fun refresh(agent: TestAgent): HttpResponse<String> =
        form(
            TOKEN,
            mapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to agent.refresh.value,
                "client_id" to agent.client.clientId.value,
            ),
        )

    private fun mcp(agent: TestAgent): HttpResponse<String> =
        http.post(
            MCP,
            """{"jsonrpc":"2.0","id":1,"method":"tools/list"}""",
            headers =
                mapOf(
                    HttpHeaders.AUTHORIZATION to "Bearer ${agent.access.value}",
                    HttpHeaders.ACCEPT to "application/json, text/event-stream",
                    CF_CONNECTING_IP to ADDRESS,
                ),
        )

    private fun form(
        path: String,
        params: Map<String, String>,
        extra: String = "",
    ): HttpResponse<String> =
        http.post(
            path,
            params.entries.joinToString("&") { (name, value) ->
                "$name=${URLEncoder.encode(value, UTF_8)}"
            } + extra,
            type = "application/x-www-form-urlencoded",
            headers = mapOf(CF_CONNECTING_IP to ADDRESS),
        )

    private fun HttpResponse<String>.isEmptyOk() {
        statusCode() shouldBe 200
        body() shouldBe ""
        headers().firstValue(HttpHeaders.CACHE_CONTROL).get() shouldBe "no-store"
    }

    private fun HttpResponse<String>.isInvalidGrant() {
        statusCode() shouldBe 400
        json.readTree(body())["error"].asString() shouldBe "invalid_grant"
    }

    private fun HttpResponse<String>.isInvalidRequest(parameter: String) {
        statusCode() shouldBe 400
        val answer = json.readTree(body())
        answer["error"].asString() shouldBe "invalid_request"
        answer["error_description"].asString() shouldBe parameter
    }

    private companion object {
        const val REVOKE = "/oauth/revoke"
        const val TOKEN = "/oauth/token"
        const val MCP = "/mcp"
        const val CF_CONNECTING_IP = "CF-Connecting-IP"
        const val ADDRESS = "203.0.113.9"
    }
}
