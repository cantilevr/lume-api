package com.lumeserve.api.notification.internal.adapter.smtp

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.MagicLinkId
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.slf4j.LoggerFactory
import org.springframework.mail.javamail.JavaMailSenderImpl
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.ServerSocket
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import java.util.UUID

@Isolated
class SmtpEmailSenderTest {
    private val meters = SimpleMeterRegistry()
    private val logger = LoggerFactory.getLogger(OutsideCalls::class.java) as Logger
    private val lines = ListAppender<ILoggingEvent>().also { it.start() }.also(logger::addAppender)
    private val sender = SmtpEmailSender(Mailpit.mail, FROM, OutsideCalls(meters))

    @AfterEach
    fun stop() {
        logger.detachAppender(lines)
    }

    @Test
    fun `it sends the email to the SMTP server, from the API's address, as text and HTML`() {
        // given
        val email = anEmail()

        // when
        sender.send(email)

        // then
        val received = Mailpit.messageTo(email.to)
        received["From"]["Name"].asString() shouldBe "lume"
        received["From"]["Address"].asString() shouldBe "no-reply@lumeserve.com"
        received["To"].single()["Address"].asString() shouldBe email.to.value
        received["Subject"].asString() shouldBe "Entrar no lume — já"
        received["Text"].asString().trim() shouldBe "Olá, Ana"
        received["HTML"].asString().trim() shouldBe "<p>Olá, Ana</p>"
    }

    @Test
    fun `a sent email writes a done line, and times the call`() {
        // given
        val email = anEmail()

        // when
        sender.send(email)

        // then
        val line = lines.list.single()
        line.level shouldBe Level.INFO
        fieldsOf(line) - "duration_ms" shouldBe
            mapOf("service" to "smtp", "operation" to "send_email", "outcome" to "done")
        timedCalls("done") shouldBe 1
    }

    @Test
    fun `an SMTP server that can't be reached throws, after a failed line`() {
        // given
        val down = SmtpEmailSender(Mailpit.mailAt(closedPort()), FROM, OutsideCalls(meters))

        // when
        shouldThrowAny { down.send(anEmail()) }

        // then
        val line = lines.list.single()
        line.level shouldBe Level.WARN
        fieldsOf(line) - "duration_ms" shouldBe
            mapOf("service" to "smtp", "operation" to "send_email", "outcome" to "failed")
        timedCalls("failed") shouldBe 1
    }

    private fun closedPort(): Int = ServerSocket(0).use { it.localPort }

    private fun fieldsOf(line: ILoggingEvent): Map<String, Any?> =
        line.keyValuePairs.orEmpty().associate { it.key to it.value }

    private fun timedCalls(outcome: String): Long =
        meters
            .find(OutsideCalls.NAME)
            .tags("service", "smtp", "operation", "send_email", "outcome", outcome)
            .timer()
            ?.count() ?: 0

    private fun anEmail() =
        OutgoingEmail(
            Email.of("ana-${UUID.randomUUID()}@example.com"),
            "Entrar no lume — já",
            "<p>Olá, Ana</p>",
            "Olá, Ana",
            MagicLinkId(UUID.randomUUID()),
            Instant.parse("2026-12-02T10:15:30.123456Z"),
        )

    private companion object {
        const val FROM = "lume <no-reply@lumeserve.com>"
    }
}

private object Mailpit {
    private const val SMTP_PORT = 1025
    private const val API_PORT = 8025

    private val container: GenericContainer<*> by lazy {
        GenericContainer("axllent/mailpit:v1.34.1")
            .withExposedPorts(SMTP_PORT, API_PORT)
            .waitingFor(Wait.forHttp("/readyz").forPort(API_PORT))
            .also { it.start() }
    }

    private val http = HttpClient.newHttpClient()
    private val json = JsonMapper.builder().build()

    val mail: JavaMailSenderImpl by lazy { mailAt(container.getMappedPort(SMTP_PORT)) }

    fun mailAt(port: Int): JavaMailSenderImpl =
        JavaMailSenderImpl().apply {
            host = container.host
            this.port = port
            javaMailProperties["mail.smtp.connectiontimeout"] = "2000"
        }

    fun messageTo(to: Email): JsonNode {
        val query = URLEncoder.encode("to:\"${to.value}\"", Charsets.UTF_8)
        val found = get("/api/v1/search?query=$query")["messages"].single()
        return get("/api/v1/message/${found["ID"].asString()}")
    }

    private fun get(path: String): JsonNode {
        val base = "http://${container.host}:${container.getMappedPort(API_PORT)}"
        val answer =
            http.send(
                HttpRequest.newBuilder(URI.create(base + path)).build(),
                HttpResponse.BodyHandlers.ofString(),
            )
        return json.readTree(answer.body())
    }
}
