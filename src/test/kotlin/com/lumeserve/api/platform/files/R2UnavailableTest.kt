package com.lumeserve.api.platform.files

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.any
import com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.anyUrl
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig
import com.lumeserve.api.platform.error.Unavailable
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.platform.testing.IntegrationTest
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldNotBeInstanceOf
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import software.amazon.awssdk.services.s3.model.S3Exception
import java.net.ServerSocket
import java.net.URI
import java.util.UUID

@IntegrationTest
class R2UnavailableTest {
    private val r2 = WireMockServer(wireMockConfig().bindAddress("127.0.0.1").dynamicPort())
    private val meters = SimpleMeterRegistry()
    private val key =
        FileKey("pending/accounts/${UUID.randomUUID()}/${UUID.randomUUID()}")

    @BeforeEach
    fun start() = r2.start()

    @AfterEach
    fun stop() = r2.stop()

    @Test
    fun `R2 answering 5xx is unavailable, after the client's three attempts`() {
        // given
        r2.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(503)))

        // when
        val refusal = shouldThrow<Unavailable> { storeAt(URI.create(r2.baseUrl())).describe(key) }

        // then
        refusal.code.key shouldBe "server.unavailable"
        r2.findAll(anyRequestedFor(anyUrl())).size shouldBe 3
        failedCalls() shouldBe 1
    }

    @Test
    fun `R2 answering too late is unavailable`() {
        // given
        r2.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200).withFixedDelay(4_000)))

        // when
        val refusal = shouldThrow<Unavailable> { storeAt(URI.create(r2.baseUrl())).describe(key) }

        // then
        refusal.code.key shouldBe "server.unavailable"
    }

    @Test
    fun `R2 that can't be reached is unavailable`() {
        // given
        val closed = ServerSocket(0).use { it.localPort }

        // when
        val refusal =
            shouldThrow<Unavailable> {
                storeAt(
                    URI.create("http://localhost:$closed"),
                ).describe(key)
            }

        // then
        refusal.code.key shouldBe "server.unavailable"
    }

    @Test
    fun `R2 refusing the request, other than gone, isn't unavailable`() {
        // given
        r2.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(403)))

        // when
        val failure = shouldThrow<S3Exception> { storeAt(URI.create(r2.baseUrl())).describe(key) }

        // then
        failure.shouldNotBeInstanceOf<Unavailable>()
        failure.statusCode() shouldBe 403
    }

    private fun failedCalls(): Long =
        meters
            .find(OutsideCalls.NAME)
            .tag("outcome", "failed")
            .timer()
            ?.count() ?: 0

    private fun storeAt(endpoint: URI): R2FileStore {
        val settings =
            FilesSettings(
                bucket = "lume-files",
                endpoint = endpoint,
                accessKeyId = "test",
                secretAccessKey = "test",
                publicBaseUrl = URI.create("https://files.test"),
            )
        val config = FilesConfig()
        return R2FileStore(
            config.s3Client(settings),
            config.s3Presigner(settings),
            settings,
            OutsideCalls(meters),
        )
    }
}
