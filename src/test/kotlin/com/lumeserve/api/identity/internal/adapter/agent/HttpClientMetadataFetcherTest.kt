package com.lumeserve.api.identity.internal.adapter.agent

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.anyUrl
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.notFound
import com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.temporaryRedirect
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig
import com.lumeserve.api.identity.internal.adapter.agent.HttpClientMetadataFetcher.Companion.MAX_BYTES
import com.lumeserve.api.identity.internal.core.application.port.ClientMetadata
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.platform.testing.IntegrationTest
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.apache.hc.core5.ssl.SSLContexts
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.net.InetAddress
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

@IntegrationTest
class HttpClientMetadataFetcherTest {
    private val site =
        WireMockServer(
            wireMockConfig()
                .bindAddress("127.0.0.1")
                .httpDisabled(true)
                .dynamicHttpsPort()
                .keystorePath(KEYSTORE)
                .keystoreType("PKCS12")
                .keystorePassword(PASSWORD)
                .keyManagerPassword(PASSWORD),
        )
    private val meters = SimpleMeterRegistry()
    private val asked = CopyOnWriteArrayList<String>()
    private val loopback = InetAddress.getByName("127.0.0.1")

    @BeforeEach
    fun start() {
        site.start()
    }

    @AfterEach
    fun stop() {
        site.stop()
    }

    @Test
    fun `a document is read into its id, name, redirect URIs and auth method, the rest ignored`() {
        // given
        val url = url()
        site.stubFor(
            get("/client.json").willReturn(
                okJson(
                    """
                    {
                      "client_id": "${url.value}",
                      "client_name": "Agent",
                      "redirect_uris": ["https://agent.test/callback", "http://127.0.0.1/callback"],
                      "token_endpoint_auth_method": "none",
                      "logo_uri": "https://agent.test/logo.png",
                      "grant_types": ["authorization_code"]
                    }
                    """,
                ),
            ),
        )

        // when
        val document = fetcher().fetch(url)

        // then
        document shouldBe
            ClientMetadata(
                clientId = url.value,
                clientName = "Agent",
                redirectUris = listOf("https://agent.test/callback", "http://127.0.0.1/callback"),
                tokenEndpointAuthMethod = "none",
            )
        site.verify(
            getRequestedFor(urlEqualTo("/client.json"))
                .withHeader("Accept", equalTo("application/json")),
        )
    }

    @Test
    fun `a document with only its client id has no name, redirect URIs or auth method`() {
        // given
        val url = url()
        site.stubFor(
            get("/client.json").willReturn(
                okJson(
                    """{"client_id": "${url.value}", "client_name": null, "redirect_uris": null}""",
                ),
            ),
        )

        // when
        val document = fetcher().fetch(url)

        // then
        document shouldBe ClientMetadata(url.value, null, emptyList(), null)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "not json",
            "[]",
            """{}""",
            """{"client_id": 1}""",
            """{"client_id": "https://agent.test/c.json", "client_name": 1}""",
            """{"client_id": "https://agent.test/c.json", "redirect_uris": "https://agent.test/cb"}""",
            """{"client_id": "https://agent.test/c.json", "redirect_uris": [1]}""",
            """{"client_id": "https://agent.test/c.json", "token_endpoint_auth_method": true}""",
        ],
    )
    fun `a document that can't be read is unreadable`(body: String) {
        // given
        site.stubFor(get("/client.json").willReturn(okJson(body)))

        // then
        shouldBeUnreadable { fetcher().fetch(url()) }
    }

    @Test
    fun `an answer that isn't application-json is unreadable`() {
        // given
        site.stubFor(
            get("/client.json").willReturn(okForContentType("text/html", """{"client_id": "x"}""")),
        )

        // then
        shouldBeUnreadable { fetcher().fetch(url()) }
    }

    @ParameterizedTest
    @ValueSource(ints = [404, 503])
    fun `an answer other than 2xx is unreadable, never unavailable`(status: Int) {
        // given
        site.stubFor(get("/client.json").willReturn(aResponse().withStatus(status)))

        // then
        shouldBeUnreadable { fetcher().fetch(url()) }
    }

    @Test
    fun `a redirect isn't followed`() {
        // given
        val url = url()
        site.stubFor(get("/moved.json").willReturn(temporaryRedirect("/client.json")))
        site.stubFor(get("/client.json").willReturn(okJson("""{"client_id": "${url.value}"}""")))

        // then
        shouldBeUnreadable { fetcher().fetch(url("/moved.json")) }
        site.verify(0, getRequestedFor(urlEqualTo("/client.json")))
    }

    @Test
    fun `an answer slower than 5 seconds is unreadable`() {
        // given
        site.stubFor(
            get("/client.json").willReturn(okJson("""{"client_id": "x"}""").withFixedDelay(6_000)),
        )

        // then
        shouldBeUnreadable { fetcher().fetch(url()) }
    }

    @Test
    fun `an answer trickling in over 5 seconds is cut at 5`() {
        // given
        val url = url()
        site.stubFor(
            get("/client.json").willReturn(
                okJson("""{"client_id": "${url.value}", "client_name": "${"a".repeat(100)}"}""")
                    .withChunkedDribbleDelay(8, 8_000),
            ),
        )
        val started = System.nanoTime()

        // when
        shouldBeUnreadable { fetcher().fetch(url) }

        // then
        Duration.ofNanos(System.nanoTime() - started).toMillis() shouldBeLessThan 6_500
    }

    @Test
    fun `a host resolving slower than 5 seconds is unreadable within 5`() {
        // given
        val fetcher =
            fetcher(
                answers = {
                    Thread.sleep(9_000)
                    listOf(loopback)
                },
            )
        val started = System.nanoTime()

        // when
        shouldBeUnreadable { fetcher.fetch(url()) }

        // then
        Duration.ofNanos(System.nanoTime() - started).toMillis() shouldBeLessThan 6_500
    }

    @Test
    fun `slow fetches to one host don't hold up another fetch`() {
        // given
        val url = url()
        site.stubFor(
            get("/slow.json").willReturn(okJson("""{"client_id": "x"}""").withFixedDelay(3_000)),
        )
        site.stubFor(get("/client.json").willReturn(okJson("""{"client_id": "${url.value}"}""")))
        val fetcher = fetcher()
        val slow = (1..10).map { Thread.ofVirtual().start { fetcher.fetch(url("/slow.json")) } }
        val slowRequests = getRequestedFor(urlEqualTo("/slow.json"))
        await().atMost(Duration.ofSeconds(2)).until { site.findAll(slowRequests).size == 10 }

        // when
        val document = fetcher.fetch(url)

        // then
        document.clientId shouldBe url.value
        slow.forEach(Thread::join)
    }

    @Test
    fun `a document of 5 KB is read`() {
        // given
        val url = url()
        site.stubFor(get("/client.json").willReturn(okJson(documentOf(url, MAX_BYTES))))

        // when
        val document = fetcher().fetch(url)

        // then
        document.clientId shouldBe url.value
    }

    @Test
    fun `an answer over 5 KB is unreadable`() {
        // given
        val url = url()
        site.stubFor(
            get("/client.json").willReturn(okJson(documentOf(url, MAX_BYTES + 1))),
        )

        // then
        shouldBeUnreadable { fetcher().fetch(url) }
    }

    @Test
    fun `an answer over 5 KB with no length given is unreadable`() {
        // given
        val url = url()
        site.stubFor(
            get("/client.json").willReturn(
                okJson(documentOf(url, MAX_BYTES + 1)).withChunkedDribbleDelay(2, 10),
            ),
        )

        // then
        shouldBeUnreadable { fetcher().fetch(url) }
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://user:secret@agent.test:{port}/client.json",
            "https://agent.test:{other}/client.json",
            "https://agent.test/client.json",
        ],
    )
    fun `a URL with a user, or on another port, isn't fetched`(raw: String) {
        // given
        val port = site.httpsPort()
        val url =
            ClientIdentifier.parse(raw.replace("{port}", "$port").replace("{other}", "${port + 1}"))

        // then
        shouldBeUnreadable { fetcher().fetch(url) }
        asked.shouldBeEmpty()
    }

    @Test
    fun `a registered client's id isn't fetched`() {
        // given
        val registered = ClientIdentifier.parse("lume-client-0193b0a8-0000-7000-8000-000000000000")

        // then
        shouldBeUnreadable { fetcher().fetch(registered) }
        asked.shouldBeEmpty()
    }

    @Test
    fun `a host resolving to a refused address isn't fetched`() {
        // given
        val url = url()
        site.stubFor(get("/client.json").willReturn(okJson("""{"client_id": "${url.value}"}""")))
        val fetcher = fetcher(answers = { listOf(loopback) }, refuses = RefusedAddresses::refuses)

        // then
        shouldBeUnreadable { fetcher.fetch(url) }
        asked shouldBe listOf("agent.test")
        site.verify(0, anyRequestedFor(anyUrl()))
        timedCalls("failed") shouldBe 0
    }

    @Test
    fun `a host resolving to one good address and one refused isn't fetched`() {
        // given
        val url = url()
        site.stubFor(get("/client.json").willReturn(okJson("""{"client_id": "${url.value}"}""")))
        val answers = listOf(loopback, InetAddress.getByName("10.0.0.1"))
        val fetcher =
            fetcher(answers = { answers }, refuses = {
                it != loopback &&
                    RefusedAddresses.refuses(it)
            })

        // then
        shouldBeUnreadable { fetcher.fetch(url) }
        site.verify(0, anyRequestedFor(anyUrl()))
    }

    @Test
    fun `a refused address written in the URL isn't fetched`() {
        // given
        val fetcher =
            fetcher(
                answers = { InetAddress.getAllByName(it).toList() },
                refuses = RefusedAddresses::refuses,
            )

        // then
        shouldBeUnreadable { fetcher.fetch(url(host = "127.0.0.1")) }
        asked shouldBe listOf("127.0.0.1")
        site.verify(0, anyRequestedFor(anyUrl()))
    }

    @Test
    fun `the address checked is the one connected to, the host resolved once`() {
        // given
        val url = url()
        site.stubFor(get("/client.json").willReturn(okJson("""{"client_id": "${url.value}"}""")))
        val unreachable = InetAddress.getByName("192.0.2.1")
        val fetcher =
            fetcher(answers = { if (asked.size == 1) listOf(loopback) else listOf(unreachable) })

        // when
        val document = fetcher.fetch(url)

        // then
        document.clientId shouldBe url.value
        asked shouldBe listOf("agent.test")
    }

    @Test
    fun `TLS is checked against the URL's host`() {
        // given
        site.stubFor(get("/client.json").willReturn(okJson("""{"client_id": "x"}""")))

        // then
        shouldBeUnreadable { fetcher().fetch(url(host = "other.test")) }
        site.verify(0, anyRequestedFor(anyUrl()))
    }

    @Test
    fun `each fetch is timed as an outside call, done or failed`() {
        // given
        val url = url()
        site.stubFor(get("/client.json").willReturn(okJson("""{"client_id": "${url.value}"}""")))
        site.stubFor(get("/gone.json").willReturn(notFound()))

        // when
        fetcher().fetch(url)
        shouldBeUnreadable { fetcher().fetch(url("/gone.json")) }

        // then
        timedCalls("done") shouldBe 1
        timedCalls("failed") shouldBe 1
    }

    private fun fetcher(
        answers: (String) -> List<InetAddress> = { listOf(loopback) },
        refuses: (InetAddress) -> Boolean = { false },
    ): HttpClientMetadataFetcher {
        val dns =
            CheckedDns(
                resolve = { host ->
                    asked += host
                    answers(host)
                },
                refuses = refuses,
            )
        val trust =
            SSLContexts
                .custom()
                .loadTrustMaterial(javaClass.getResource("/$KEYSTORE"), PASSWORD.toCharArray())
                .build()
        return HttpClientMetadataFetcher(
            ClientMetadataConfig.client(RestClient.builder(), dns, trust),
            JsonMapper.builder().build(),
            OutsideCalls(meters),
            site.httpsPort(),
        )
    }

    private fun url(
        path: String = "/client.json",
        host: String = "agent.test",
    ) = ClientIdentifier.parse("https://$host:${site.httpsPort()}$path")

    private fun documentOf(
        url: ClientIdentifier,
        bytes: Int,
    ): String {
        val bare = """{"client_id": "${url.value}", "padding": ""}"""
        val padding = "a".repeat(bytes - bare.length)
        return """{"client_id": "${url.value}", "padding": "$padding"}"""
    }

    private fun shouldBeUnreadable(fetch: () -> Unit) {
        shouldThrow<Refused> { fetch() }.code.key shouldBe IdentityErrors.OAUTH_CLIENT_UNREADABLE
    }

    private fun timedCalls(outcome: String): Long =
        meters
            .find(OutsideCalls.NAME)
            .tag("service", HttpClientMetadataFetcher.SERVICE)
            .tag("outcome", outcome)
            .timer()
            ?.count() ?: 0

    private companion object {
        const val KEYSTORE = "tls/agent-test.p12"
        const val PASSWORD = "lume-test"
    }
}
