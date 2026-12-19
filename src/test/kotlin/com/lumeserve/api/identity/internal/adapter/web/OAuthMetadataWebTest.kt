package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.platform.testing.WebTest
import org.junit.jupiter.api.Test
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.client.RestTestClient

class OAuthMetadataWebTest(
    client: RestTestClient,
) : WebTest(client) {
    @Test
    fun `the authorization server's metadata names its endpoints and what it supports`() {
        // when
        val response = client.get().uri("/.well-known/oauth-authorization-server").exchange()

        // then
        response
            .expectStatus()
            .isOk
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectHeader()
            .valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
            .expectBody()
            .json(
                """
                {
                  "issuer": "$ISSUER",
                  "authorization_endpoint": "$ISSUER/oauth/authorize",
                  "token_endpoint": "$ISSUER/oauth/token",
                  "registration_endpoint": "$ISSUER/oauth/register",
                  "revocation_endpoint": "$ISSUER/oauth/revoke",
                  "response_types_supported": ["code"],
                  "grant_types_supported": ["authorization_code", "refresh_token"],
                  "code_challenge_methods_supported": ["S256"],
                  "token_endpoint_auth_methods_supported": ["none"],
                  "revocation_endpoint_auth_methods_supported": ["none"],
                  "client_id_metadata_document_supported": true,
                  "authorization_response_iss_parameter_supported": true
                }
                """,
                JsonCompareMode.STRICT,
            )
    }

    @Test
    fun `the protected resource's metadata names mcp and its authorization server`() {
        // when
        val response = client.get().uri("/.well-known/oauth-protected-resource/mcp").exchange()

        // then
        response
            .expectStatus()
            .isOk
            .expectHeader()
            .valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
            .expectBody()
            .json(
                """
                {
                  "resource": "$ISSUER/mcp",
                  "authorization_servers": ["$ISSUER"],
                  "bearer_methods_supported": ["header"],
                  "resource_name": "lume"
                }
                """,
                JsonCompareMode.STRICT,
            )
    }

    @Test
    fun `there's no protected resource's metadata at the root`() {
        // when
        val response = client.get().uri("/.well-known/oauth-protected-resource").exchange()

        // then
        response.expectStatus().isNotFound
    }

    private companion object {
        const val ISSUER = "https://api.lumeserve.test"
    }
}
