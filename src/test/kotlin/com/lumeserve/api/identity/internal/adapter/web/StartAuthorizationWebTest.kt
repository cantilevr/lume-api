package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.AuthorizationRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.Pkce
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.web.Http
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.Test
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.client.RestTestClient
import java.net.URLEncoder
import java.net.http.HttpResponse
import java.util.UUID
import kotlin.text.Charsets.UTF_8

@Import(IdentityFixtures::class)
class StartAuthorizationWebTest(
    client: RestTestClient,
    @LocalServerPort port: Int,
    private val agents: AgentBuilder,
    private val authorizations: AuthorizationRows,
) : WebTest(client) {
    private val http = Http(port)

    @Test
    fun `a good request is kept, and the browser sent to the connect page with its id`() {
        // given
        val agent = agents.aClient()

        // when
        val response = authorize(goodParams(agent) + ("resource" to "$ISSUER/mcp"))

        // then
        response.statusCode() shouldBe 302
        response.headers().firstValue(HttpHeaders.CACHE_CONTROL).get() shouldBe "no-store"
        val location = locationOf(response)
        location shouldStartWith "$CONNECT?authorization="
        val id = AuthorizationId(UUID.fromString(location.substringAfter("authorization=")))
        authorizations
            .find(id)
            .shouldNotBeNull()
            .request.clientId shouldBe agent.clientId
    }

    @Test
    fun `an unknown client goes to the connect page with the error, not to the redirect URI`() {
        // when
        val response =
            authorize(
                goodParams(agents.aClient()) + ("client_id" to "lume-client-${UUID.randomUUID()}"),
            )

        // then
        locationOf(response) shouldBe "$CONNECT?error=identity.oauth_client.unknown"
    }

    @Test
    fun `a redirect URI the client doesn't list goes to the connect page, never to it`() {
        // when
        val response =
            authorize(goodParams(agents.aClient()) + ("redirect_uri" to "https://evil.example/cb"))

        // then
        locationOf(response) shouldBe "$CONNECT?error=identity.oauth_client.redirect_invalid"
    }

    @Test
    fun `a response type other than code goes back with the error, the state and iss`() {
        // when
        val response = authorize(goodParams(agents.aClient()) + ("response_type" to "token"))

        // then
        locationOf(response) shouldBe
            "$CALLBACK?error=unsupported_response_type&state=$STATE&iss=${encode(ISSUER)}"
    }

    @Test
    fun `a plain code_challenge_method goes back as invalid_request`() {
        // when
        val response =
            authorize(goodParams(agents.aClient()) + ("code_challenge_method" to "plain"))

        // then
        locationOf(response) shouldBe
            "$CALLBACK?error=invalid_request&state=$STATE&iss=${encode(ISSUER)}"
    }

    @Test
    fun `a resource other than lume's MCP server goes back as invalid_target`() {
        // when
        val response =
            authorize(
                goodParams(agents.aClient()) + ("resource" to "https://elsewhere.example/mcp"),
            )

        // then
        locationOf(response) shouldBe
            "$CALLBACK?error=invalid_target&state=$STATE&iss=${encode(ISSUER)}"
    }

    @Test
    fun `an error sent to a redirect URI that has a query keeps it`() {
        // given
        val withQuery = "https://agent.example/callback?tenant=a%20b"
        val agent = agents.aClient(redirectUris = listOf(RedirectUri.of(withQuery)))

        // when
        val response =
            authorize(
                goodParams(agent) + ("redirect_uri" to withQuery) + ("response_type" to "token"),
            )

        // then
        locationOf(response) shouldBe
            "$withQuery&error=unsupported_response_type&state=$STATE&iss=${encode(ISSUER)}"
    }

    @Test
    fun `a loopback redirect URI matches on any port`() {
        // given
        val agent = agents.aClient(redirectUris = listOf(RedirectUri.of("http://127.0.0.1/cb")))

        // when
        val response =
            authorize(goodParams(agent) + ("redirect_uri" to "http://127.0.0.1:53682/cb"))

        // then
        locationOf(response) shouldStartWith "$CONNECT?authorization="
    }

    @Test
    fun `an https redirect URI matches only exactly`() {
        // when
        val response =
            authorize(
                goodParams(agents.aClient()) +
                    ("redirect_uri" to "https://agent.example:443/callback"),
            )

        // then
        locationOf(response) shouldBe "$CONNECT?error=identity.oauth_client.redirect_invalid"
    }

    @Test
    fun `a parameter sent twice is refused as that parameter`() {
        // given
        val agent = agents.aClient()
        val query = query(goodParams(agent))

        // when
        val client = http.get("$PATH?$query&client_id=${encode(agent.clientId.value)}")
        val state = http.get("$PATH?$query&state=other")

        // then
        locationOf(client) shouldBe "$CONNECT?error=identity.oauth_client.unknown"
        locationOf(state) shouldBe "$CALLBACK?error=invalid_request&iss=${encode(ISSUER)}"
    }

    private fun goodParams(agent: OAuthClient): Map<String, String> =
        mapOf(
            "response_type" to "code",
            "client_id" to agent.clientId.value,
            "redirect_uri" to CALLBACK,
            "code_challenge" to Pkce.challengeOf(Pkce.aVerifier()).value,
            "code_challenge_method" to "S256",
            "state" to STATE,
            "scope" to "anything",
        )

    private fun authorize(params: Map<String, String>): HttpResponse<String> =
        http.get("$PATH?${query(params)}")

    private fun query(params: Map<String, String>) =
        params.entries.joinToString("&") { (name, value) -> "$name=${encode(value)}" }

    private fun locationOf(response: HttpResponse<String>): String {
        response.statusCode() shouldBe 302
        return response.headers().firstValue(HttpHeaders.LOCATION).get()
    }

    private fun encode(value: String) = URLEncoder.encode(value, UTF_8)

    private companion object {
        const val PATH = "/oauth/authorize"
        const val ISSUER = "https://api.lumeserve.test"
        const val CONNECT = "https://console.lumeserve.test/connect"
        const val CALLBACK = "https://agent.example/callback"
        const val STATE = "agent-state"
    }
}
