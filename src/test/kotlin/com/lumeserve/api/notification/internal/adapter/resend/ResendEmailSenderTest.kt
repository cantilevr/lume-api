package com.lumeserve.api.notification.internal.adapter.resend

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.equalToJson
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.post
import com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig
import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.MagicLinkId
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.slf4j.LoggerFactory
import org.springframework.web.client.RestClient
import java.time.Instant
import java.util.UUID

@IntegrationTest
@Isolated
class ResendEmailSenderTest {
    private val resend = WireMockServer(wireMockConfig().bindAddress("127.0.0.1").dynamicPort())
    private val meters = SimpleMeterRegistry()
    private val logger = LoggerFactory.getLogger(OutsideCalls::class.java) as Logger
    private val lines = ListAppender<ILoggingEvent>().also { it.start() }.also(logger::addAppender)
    private lateinit var sender: ResendEmailSender

    @BeforeEach
    fun start() {
        resend.start()
        val client = ResendConfig.client(RestClient.builder(), resend.baseUrl(), "re_test_key")
        sender = ResendEmailSender(client, FROM, OutsideCalls(meters))
    }

    @AfterEach
    fun stop() {
        resend.stop()
        logger.detachAppender(lines)
    }

    @Test
    fun `it posts the email to Resend with its key, from the API's address`() {
        // given
        resend.stubFor(post(urlEqualTo("/emails")).willReturn(okJson("""{"id":"email-1"}""")))
        val email = anEmail()

        // when
        sender.send(email)

        // then
        resend.verify(
            postRequestedFor(urlEqualTo("/emails"))
                .withHeader("Authorization", equalTo("Bearer re_test_key"))
                .withHeader("Idempotency-Key", equalTo(email.idempotencyKey()))
                .withRequestBody(
                    equalToJson(
                        """
                        {
                          "from": "$FROM",
                          "to": ["ana@example.com"],
                          "subject": "Entrar no lume",
                          "html": "<p>html</p>",
                          "text": "text"
                        }
                        """,
                    ),
                ),
        )
    }

    @Test
    fun `a sent email writes a done line with Resend's id, and times the call`() {
        // given
        resend.stubFor(post(urlEqualTo("/emails")).willReturn(okJson("""{"id":"email-2"}""")))

        // when
        sender.send(anEmail())

        // then
        val line = lines.list.single()
        line.level shouldBe Level.INFO
        fieldsOf(line) - "duration_ms" shouldBe
            mapOf(
                "service" to "resend",
                "operation" to "send_email",
                "outcome" to "done",
                "status" to 200,
                "external_id" to "email-2",
            )
        timedCalls("done") shouldBe 1
    }

    @Test
    fun `a refused email throws, after a failed line with Resend's status`() {
        // given
        resend.stubFor(
            post(urlEqualTo("/emails")).willReturn(
                aResponse().withStatus(422).withBody("""{"message":"Invalid `from` field"}"""),
            ),
        )

        // when
        shouldThrowAny { sender.send(anEmail()) }

        // then
        val line = lines.list.single()
        line.level shouldBe Level.WARN
        fieldsOf(line) - "duration_ms" shouldBe
            mapOf(
                "service" to "resend",
                "operation" to "send_email",
                "outcome" to "failed",
                "status" to 422,
            )
        timedCalls("failed") shouldBe 1
    }

    @Test
    fun `a Resend outage throws too, so the delivery is retried`() {
        // given
        resend.stubFor(post(urlEqualTo("/emails")).willReturn(aResponse().withStatus(503)))

        // when
        shouldThrowAny { sender.send(anEmail()) }

        // then
        fieldsOf(lines.list.single())["status"] shouldBe 503
        timedCalls("failed") shouldBe 1
    }

    private fun fieldsOf(line: ILoggingEvent): Map<String, Any?> =
        line.keyValuePairs.orEmpty().associate { it.key to it.value }

    private fun timedCalls(outcome: String): Long =
        meters
            .find(OutsideCalls.NAME)
            .tags("service", "resend", "operation", "send_email", "outcome", outcome)
            .timer()
            ?.count() ?: 0

    private fun anEmail() =
        OutgoingEmail(
            Email.of("ana@example.com"),
            "Entrar no lume",
            "<p>html</p>",
            "text",
            MagicLinkId(UUID.randomUUID()),
            Instant.parse("2026-12-02T10:15:30.123456Z"),
        )

    private companion object {
        const val FROM = "lume <no-reply@lumeserve.com>"
    }
}
