package com.lumeserve.api.identity.testing

import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.maps.shouldContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpHeaders
import java.net.http.HttpRequest
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import java.util.UUID
import kotlin.text.Charsets.UTF_8

class OAuthAgent(
    private val mcp: String,
    private val redirectUri: String,
    private val document: String? = null,
    private val consent: (connectPage: URI) -> URI,
) {
    private val http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build()
    private val json = JsonMapper.builder().build()

    var clientId: String? = null
        private set
    var accessToken: String? = null
        private set

    fun connect(challenge: HttpHeaders) {
        accessToken shouldBe null
        val resource = getJson(URI(resourceMetadataOf(challenge)))
        resource["resource"] shouldBe mcp
        val issuer = (resource["authorization_servers"] as List<*>).first() as String
        val server = getJson(URI("$issuer/.well-known/oauth-authorization-server"))
        server["issuer"] shouldBe issuer
        (server["code_challenge_methods_supported"] as List<*>) shouldContain "S256"

        val client = clientIdFrom(server)
        val verifier = Pkce.aVerifier()
        val state = UUID.randomUUID().toString()
        val connectPage =
            authorize(
                server["authorization_endpoint"] as String,
                mapOf(
                    "response_type" to "code",
                    "client_id" to client,
                    "redirect_uri" to redirectUri,
                    "code_challenge" to Pkce.challengeOf(verifier).value,
                    "code_challenge_method" to "S256",
                    "state" to state,
                    "resource" to mcp,
                ),
            )

        val answer = queryOf(consent(connectPage))
        answer shouldContain ("state" to state)
        answer shouldContain ("iss" to issuer)
        val code = answer["code"].shouldNotBeNull()

        val token =
            postForm(
                server["token_endpoint"] as String,
                mapOf(
                    "grant_type" to "authorization_code",
                    "code" to code,
                    "redirect_uri" to redirectUri,
                    "client_id" to client,
                    "code_verifier" to verifier.value,
                    "resource" to mcp,
                ),
            )
        token["token_type"] shouldBe "Bearer"
        clientId = client
        accessToken = token["access_token"] as String
    }

    private fun clientIdFrom(server: Map<String, Any?>): String =
        if (document != null) {
            server["client_id_metadata_document_supported"] shouldBe true
            document
        } else {
            val registered =
                send(
                    HttpRequest
                        .newBuilder(URI(server["registration_endpoint"] as String))
                        .header("Content-Type", "application/json")
                        .POST(
                            BodyPublishers.ofString(
                                json.writeValueAsString(
                                    mapOf(
                                        "client_name" to "End-to-end agent",
                                        "redirect_uris" to listOf(redirectUri),
                                        "token_endpoint_auth_method" to "none",
                                        "grant_types" to
                                            listOf("authorization_code", "refresh_token"),
                                        "response_types" to listOf("code"),
                                    ),
                                ),
                            ),
                        ).build(),
                    expected = 201,
                )
            registered["client_id"] as String
        }

    private fun authorize(
        endpoint: String,
        parameters: Map<String, String>,
    ): URI {
        val response =
            http.send(
                HttpRequest.newBuilder(URI("$endpoint?${formOf(parameters)}")).GET().build(),
                BodyHandlers.discarding(),
            )
        response.statusCode() shouldBe 302
        return URI(response.headers().firstValue("Location").orElseThrow())
    }

    private fun getJson(uri: URI): Map<String, Any?> =
        send(HttpRequest.newBuilder(uri).GET().build(), expected = 200)

    private fun postForm(
        endpoint: String,
        parameters: Map<String, String>,
    ): Map<String, Any?> =
        send(
            HttpRequest
                .newBuilder(URI(endpoint))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(BodyPublishers.ofString(formOf(parameters)))
                .build(),
            expected = 200,
        )

    private fun send(
        request: HttpRequest,
        expected: Int,
    ): Map<String, Any?> {
        val response = http.send(request, BodyHandlers.ofString())
        response.statusCode() shouldBe expected
        @Suppress("UNCHECKED_CAST")
        return json.readValue(response.body(), Map::class.java) as Map<String, Any?>
    }

    companion object {
        private val RESOURCE_METADATA = Regex("""resource_metadata="([^"]+)"""")

        private fun resourceMetadataOf(challenge: HttpHeaders): String {
            val header = challenge.firstValue("WWW-Authenticate").orElseThrow()
            return RESOURCE_METADATA.find(header).shouldNotBeNull().groupValues[1]
        }

        fun queryOf(uri: URI): Map<String, String> =
            uri.rawQuery
                .split("&")
                .map { it.split("=", limit = 2) }
                .associate { (name, value) -> decode(name) to decode(value) }

        private fun formOf(parameters: Map<String, String>): String =
            parameters.entries.joinToString(
                "&",
            ) { (name, value) -> "${encode(name)}=${encode(value)}" }

        private fun encode(value: String) = URLEncoder.encode(value, UTF_8)

        private fun decode(value: String) = URLDecoder.decode(value, UTF_8)
    }
}
