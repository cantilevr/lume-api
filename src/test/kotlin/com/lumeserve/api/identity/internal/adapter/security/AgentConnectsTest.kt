package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.internal.adapter.web.RedirectResponse
import com.lumeserve.api.identity.internal.core.application.port.ClientMetadata
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.testing.FakeClientMetadataFetcher
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.OAuthAgent
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotStartWith
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport
import io.modelcontextprotocol.client.transport.customizer.McpHttpClientTransportAuthorizationErrorHandler
import io.modelcontextprotocol.modern.client.transport.HttpClientMcpTransport
import io.modelcontextprotocol.modern.client.transport.McpHttpAuthorizationErrorHandler
import io.modelcontextprotocol.modern.client.transport.McpHttpRequestCustomizer
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.DEFINED_PORT
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.util.UUID
import io.modelcontextprotocol.client.McpClient as EarlierMcpClient
import io.modelcontextprotocol.modern.client.McpClient as ModernMcpClient

@SpringBootTest(webEnvironment = DEFINED_PORT)
@AutoConfigureRestTestClient
@Import(
    TestDatabase::class,
    TestClock::class,
    FakeFileStore::class,
    AccountFixtures::class,
    IdentityFixtures::class,
)
class AgentConnectsTest(
    private val client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val fetcher: FakeClientMetadataFetcher,
) {
    private val account by lazy {
        accounts.anAccount(name = AccountName.of("Garrafeira ${UUID.randomUUID()}"))
    }
    private val owner by lazy { people.anOwner(account.id) }

    @Nested
    inner class `A registered agent` {
        @Test
        fun `connects on the 2026-07-28 protocol and reads its account`() {
            // given
            val agent = anAgent()

            // when
            val answer = onModern(agent)

            // then
            answer["id"] shouldBe account.id.value.toString()
            agent.clientId.shouldNotBeNull() shouldNotStartWith DOCUMENT_BASE
        }

        @Test
        fun `connects on the earlier protocol and reads its account`() {
            // given
            val agent = anAgent()

            // when
            val answer = onEarlier(agent)

            // then
            answer["id"] shouldBe account.id.value.toString()
            agent.clientId.shouldNotBeNull() shouldNotStartWith DOCUMENT_BASE
        }
    }

    @Nested
    inner class `An agent named by its metadata document` {
        @Test
        fun `connects on the 2026-07-28 protocol and reads its account`() {
            // given
            val document = aDocument()
            val agent = anAgent(document)

            // when
            val answer = onModern(agent)

            // then
            answer["id"] shouldBe account.id.value.toString()
            agent.clientId shouldBe document
            fetcher.fetchesOf(ClientIdentifier.parse(document)) shouldBeGreaterThan 0
        }

        @Test
        fun `connects on the earlier protocol and reads its account`() {
            // given
            val document = aDocument()
            val agent = anAgent(document)

            // when
            val answer = onEarlier(agent)

            // then
            answer["id"] shouldBe account.id.value.toString()
            agent.clientId shouldBe document
            fetcher.fetchesOf(ClientIdentifier.parse(document)) shouldBeGreaterThan 0
        }
    }

    private fun onModern(agent: OAuthAgent): Map<*, *> {
        val transport =
            HttpClientMcpTransport
                .builder("$ISSUER/mcp")
                .requestCustomizer(
                    McpHttpRequestCustomizer.fromSync { _, headers, _ ->
                        agent.accessToken?.let { headers.set("Authorization", "Bearer $it") }
                    },
                ).authorizationErrorHandler(
                    McpHttpAuthorizationErrorHandler.fromSync { _, response, _ ->
                        agent.connect(response.headers())
                        true
                    },
                ).build()
        val mcp = ModernMcpClient.sync(transport).build()

        mcp
            .tools()
            .list()
            .tools()
            .map { it.name() } shouldContain TOOL
        val result = mcp.tool(TOOL).call()
        result.isError shouldNotBe true
        return result.structuredContent() as Map<*, *>
    }

    private fun onEarlier(agent: OAuthAgent): Map<*, *> {
        val transport =
            HttpClientStreamableHttpTransport
                .builder(ISSUER)
                .endpoint("/mcp")
                .addHttpRequestCustomizer { request, _, _, _, _ ->
                    agent.accessToken?.let { request.header("Authorization", "Bearer $it") }
                }.authorizationErrorHandler(
                    McpHttpClientTransportAuthorizationErrorHandler.fromSync { _, response, _ ->
                        agent.connect(response.headers())
                        true
                    },
                ).build()
        val mcp = EarlierMcpClient.sync(transport).build()

        mcp.use {
            it.initialize()
            it.listTools().tools().map { tool -> tool.name() } shouldContain TOOL
            val result = it.callTool(CallToolRequest.builder(TOOL).build())
            result.isError shouldNotBe true
            return result.structuredContent() as Map<*, *>
        }
    }

    private fun anAgent(document: String? = null) = OAuthAgent(REDIRECT_URI, document, ::allow)

    private fun aDocument(): String {
        val url = "$DOCUMENT_BASE${UUID.randomUUID()}.json"
        fetcher.serve(
            ClientIdentifier.parse(url),
            ClientMetadata(url, "End-to-end agent", listOf(REDIRECT_URI), "none"),
        )
        return url
    }

    private fun allow(connectPage: URI): URI {
        "${connectPage.scheme}://${connectPage.authority}${connectPage.path}" shouldBe CONNECT_URL
        val authorization = OAuthAgent.queryOf(connectPage)["authorization"].shouldNotBeNull()
        val person = signedIn.signedIn(owner)
        client
            .get()
            .uri("/identity/authorizations/{id}", authorization)
            .headers(person)
            .exchange()
            .expectStatus()
            .isOk
        val allowed =
            client
                .post()
                .uri("/accounts/{accountId}/identity/agents", account.id.value)
                .headers(person)
                .headers { it.set("Idempotency-Key", UUID.randomUUID().toString()) }
                .contentType(MediaType.APPLICATION_JSON)
                .body(mapOf("authorization" to authorization))
                .exchange()
                .expectBody<RedirectResponse>()
                .returnResult()
                .responseBody
                .shouldNotBeNull()
        return URI(allowed.redirectTo)
    }

    companion object {
        private const val TOOL = "account_get_account"
        private const val REDIRECT_URI = "http://127.0.0.1:43117/callback"
        private const val DOCUMENT_BASE = "https://agent.example/"
        private const val CONNECT_URL = "https://console.lumeserve.test/connect"

        private val PORT = ServerSocket(0, 0, InetAddress.getLoopbackAddress()).use { it.localPort }
        private val ISSUER = "http://127.0.0.1:$PORT"

        @JvmStatic
        @DynamicPropertySource
        fun onLoopback(registry: DynamicPropertyRegistry) {
            registry.add("server.address") { "127.0.0.1" }
            registry.add("server.port") { PORT }
            registry.add("lume.oauth.issuer") { ISSUER }
        }
    }
}
