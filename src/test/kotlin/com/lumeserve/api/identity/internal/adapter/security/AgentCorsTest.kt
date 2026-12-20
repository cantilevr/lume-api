package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.testing.AgentCallController
import com.lumeserve.api.platform.observability.TraceIdFilter
import com.lumeserve.api.platform.security.AgentCalls
import com.lumeserve.api.platform.testing.WebTest
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.test.web.servlet.client.RestTestClient

@Import(AgentCallController::class)
class AgentCorsTest(
    client: RestTestClient,
) : WebTest(client) {
    @ParameterizedTest
    @ValueSource(
        strings = [
            AgentCalls.MCP,
            "/oauth/token",
            "/oauth/register",
            "/oauth/revoke",
            "/.well-known/oauth-protected-resource/mcp",
            "/.well-known/oauth-authorization-server",
        ],
    )
    fun `a preflight from any origin is allowed without credentials`(path: String) {
        // when
        val response = preflight(path, "POST", MCP_HEADERS)

        // then
        response.expectStatus().isOk
        response
            .expectHeader()
            .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*")
            .expectHeader()
            .doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)
            .expectHeader()
            .valueEquals(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "600")
            .expectHeader()
            .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET,POST,DELETE,OPTIONS")
            .expectHeader()
            .value(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS) {
                MCP_HEADERS.split(", ").forEach { header -> it.lowercase() shouldContain header }
            }
    }

    @ParameterizedTest
    @ValueSource(strings = ["GET", "POST", "DELETE", "OPTIONS"])
    fun `a preflight is allowed for the design's methods`(method: String) {
        // when
        val response = preflight(AgentCalls.MCP, method)

        // then
        response.expectStatus().isOk
    }

    @ParameterizedTest
    @ValueSource(strings = ["PUT", "PATCH"])
    fun `a preflight for any other method is refused`(method: String) {
        // when
        val response = preflight(AgentCalls.MCP, method)

        // then
        response.refusedCors()
    }

    @Test
    fun `a preflight sending only other headers is refused`() {
        // when
        val response = preflight(AgentCalls.MCP, "POST", "lume-api-key")

        // then
        response.refusedCors()
    }

    @Test
    fun `a request reads WWW-Authenticate, Retry-After and Lume-Trace-Id, without credentials`() {
        // when
        val response =
            client
                .post()
                .uri(AgentCalls.MCP)
                .header(HttpHeaders.ORIGIN, ELSEWHERE)
                .exchange()

        // then
        response
            .expectStatus()
            .isUnauthorized
            .expectHeader()
            .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*")
            .expectHeader()
            .doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS)
            .expectHeader()
            .value(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS) {
                it shouldContain HttpHeaders.WWW_AUTHENTICATE
                it shouldContain HttpHeaders.RETRY_AFTER
                it shouldContain TraceIdFilter.HEADER
            }
    }

    @ParameterizedTest
    @ValueSource(strings = ["/oauth/authorize", AgentCallController.OAUTH])
    fun `the rest of oauth allows no origin`(path: String) {
        // when
        val response = preflight(path, "GET")

        // then
        response.expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)
    }

    private fun preflight(
        path: String,
        method: String,
        headers: String = "authorization, content-type",
    ): RestTestClient.ResponseSpec =
        client
            .options()
            .uri(path)
            .header(HttpHeaders.ORIGIN, ELSEWHERE)
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, headers)
            .exchange()

    private fun RestTestClient.ResponseSpec.refusedCors() {
        expectStatus().isEqualTo(HttpStatus.FORBIDDEN)
        expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)
    }

    private companion object {
        const val ELSEWHERE = "https://inspector.elsewhere.test"
        const val MCP_HEADERS =
            "authorization, content-type, mcp-method, mcp-name, mcp-protocol-version"
    }
}
