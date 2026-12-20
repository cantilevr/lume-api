package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.web.Http
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.Test
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.json.JsonCompareMode
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.json.JsonMapper
import java.util.concurrent.atomic.AtomicInteger

class RegisterClientWebTest(
    client: RestTestClient,
    private val json: JsonMapper,
    @LocalServerPort port: Int,
) : WebTest(client) {
    private val http = Http(port)

    @Test
    fun `answers 201 with a new client_id, no secret, and the client's metadata`() {
        // when
        val response =
            register(
                """
                {
                  "client_name": "My agent",
                  "redirect_uris": ["https://agent.example/callback", "http://127.0.0.1:3000/cb"],
                  "token_endpoint_auth_method": "none",
                  "grant_types": ["authorization_code", "refresh_token"],
                  "response_types": ["code"],
                  "scope": "anything",
                  "logo_uri": "https://agent.example/logo.png"
                }
                """,
            )

        // then
        val body =
            response
                .expectStatus()
                .isCreated
                .expectHeader()
                .valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
                .expectBody()
                .json(
                    """
                    {
                      "client_name": "My agent",
                      "redirect_uris": ["https://agent.example/callback", "http://127.0.0.1:3000/cb"],
                      "token_endpoint_auth_method": "none",
                      "grant_types": ["authorization_code", "refresh_token"],
                      "response_types": ["code"]
                    }
                    """,
                    JsonCompareMode.LENIENT,
                ).returnResult()
                .responseBody
        val answer = json.readTree(body)
        answer["client_id"].asString() shouldStartWith "lume-client-"
        (answer["client_id_issued_at"].asLong() > 0) shouldBe true
        answer.has("client_secret") shouldBe false
        answer.propertyNames().toSet() shouldBe
            setOf(
                "client_id",
                "client_id_issued_at",
                "client_name",
                "redirect_uris",
                "token_endpoint_auth_method",
                "grant_types",
                "response_types",
            )
    }

    @Test
    fun `with only redirect URIs, is named after the first one's host`() {
        // when
        val response = register("""{"redirect_uris": ["https://agent.example/callback"]}""")

        // then
        response
            .expectStatus()
            .isCreated
            .expectBody()
            .jsonPath("$.client_name")
            .isEqualTo("agent.example")
    }

    @Test
    fun `a bad redirect URI is invalid_redirect_uri`() {
        // when
        val response = register("""{"redirect_uris": ["http://agent.example/callback"]}""")

        // then
        refused(response, "invalid_redirect_uri", "identity.oauth_client.redirect_invalid")
    }

    @Test
    fun `no redirect URI, or more than 10, is invalid_client_metadata`() {
        // given
        val eleven = (1..11).joinToString(",") { "\"https://agent.example/$it\"" }

        // when
        val none = register("""{"client_name": "My agent", "redirect_uris": []}""")
        val tooMany = register("""{"redirect_uris": [$eleven]}""")

        // then
        refused(none, "invalid_client_metadata", "identity.oauth_client.redirects_too_many")
        refused(tooMany, "invalid_client_metadata", "identity.oauth_client.redirects_too_many")
    }

    @Test
    fun `a bad name is invalid_client_metadata`() {
        // when
        val response =
            register("""{"client_name": "${"a".repeat(101)}", "redirect_uris": [$GOOD]}""")

        // then
        refused(response, "invalid_client_metadata", "identity.oauth_client.name_invalid")
    }

    @Test
    fun `an auth method other than none is invalid_client_metadata`() {
        // when
        val response =
            register(
                """{"redirect_uris": [$GOOD], "token_endpoint_auth_method": "client_secret_basic"}""",
            )

        // then
        refused(response, "invalid_client_metadata", UNSUPPORTED)
    }

    @Test
    fun `a grant or response type lume doesn't offer is invalid_client_metadata`() {
        // when
        val grant = register("""{"redirect_uris": [$GOOD], "grant_types": ["implicit"]}""")
        val response = register("""{"redirect_uris": [$GOOD], "response_types": ["token"]}""")

        // then
        refused(grant, "invalid_client_metadata", UNSUPPORTED)
        refused(response, "invalid_client_metadata", UNSUPPORTED)
    }

    @Test
    fun `a bad redirect URI with another bad field is invalid_client_metadata, naming both`() {
        // when
        val response =
            register(
                """{"client_name": "bad\u0007", "redirect_uris": ["ftp://agent.example/cb"]}""",
            )

        // then
        refused(
            response,
            "invalid_client_metadata",
            "identity.oauth_client.redirect_invalid identity.oauth_client.name_invalid",
        )
    }

    @Test
    fun `a body that can't be read is invalid_client_metadata`() {
        // when
        val response = register("""{"redirect_uris": "https://agent.example/callback"}""")

        // then
        refused(response, "invalid_client_metadata", "request.malformed")
    }

    @Test
    fun `a body that isn't JSON is invalid_client_metadata`() {
        // when
        val response = register("not json")

        // then
        refused(response, "invalid_client_metadata", "request.malformed")
    }

    @Test
    fun `a body sent as anything but JSON is invalid_client_metadata`() {
        // when
        val plain =
            client
                .post()
                .uri(PATH)
                .contentType(MediaType.TEXT_PLAIN)
                .body(BODY)
                .exchange()
        val untyped = http.post(PATH, BODY, type = null)

        // then
        refused(plain, "invalid_client_metadata", "request.malformed")
        untyped.statusCode() shouldBe 400
        untyped.body() shouldBe
            """{"error":"invalid_client_metadata","error_description":"request.malformed"}"""
    }

    @Test
    fun `a number where text belongs is invalid_client_metadata`() {
        // when
        val name = register("""{"client_name": 123, "redirect_uris": [$GOOD]}""")
        val uri = register("""{"redirect_uris": [123]}""")

        // then
        refused(name, "invalid_client_metadata", "request.malformed")
        refused(uri, "invalid_client_metadata", "request.malformed")
    }

    @Test
    fun `a blank name is as none, named after the first redirect URI's host`() {
        // when
        val response = register("""{"client_name": "  ", "redirect_uris": [$GOOD]}""")

        // then
        response
            .expectStatus()
            .isCreated
            .expectBody()
            .jsonPath("$.client_name")
            .isEqualTo("agent.example")
    }

    @Test
    fun `over 100 registrations in an hour from one address is 429 temporarily_unavailable`() {
        // given
        val address = anAddress()
        repeat(100) { register(BODY, address).expectStatus().isCreated }

        // when
        // Through plain HTTP: RestTestClient's client would wait out Retry-After and send it again.
        val response = http.post(PATH, BODY, headers = mapOf(CF_CONNECTING_IP to address))

        // then
        response.statusCode() shouldBe 429
        response.body() shouldBe """{"error":"temporarily_unavailable"}"""
        (
            response
                .headers()
                .firstValue(HttpHeaders.RETRY_AFTER)
                .get()
                .toLong() > 0
        ) shouldBe true
    }

    private fun refused(
        response: RestTestClient.ResponseSpec,
        error: String,
        description: String,
    ) {
        response
            .expectStatus()
            .isBadRequest
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody()
            .json(
                """{"error": "$error", "error_description": "$description"}""",
                JsonCompareMode.STRICT,
            )
    }

    private fun register(
        body: String,
        address: String = anAddress(),
    ): RestTestClient.ResponseSpec =
        client
            .post()
            .uri(PATH)
            .header(CF_CONNECTING_IP, address)
            .contentType(MediaType.APPLICATION_JSON)
            .body(body.trimIndent())
            .exchange()

    private fun anAddress(): String {
        val n = next.incrementAndGet()
        return "192.0.${n / 256}.${n % 256}"
    }

    private companion object {
        const val PATH = "/oauth/register"
        const val CF_CONNECTING_IP = "CF-Connecting-IP"
        const val GOOD = "\"https://agent.example/callback\""
        const val BODY = """{"redirect_uris": [$GOOD]}"""
        const val UNSUPPORTED = "identity.oauth_client.auth_method_unsupported"
        val next = AtomicInteger()
    }
}
