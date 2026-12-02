package com.lumeserve.api.platform.observability

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.slf4j.LoggerFactory
import java.time.Duration

@Isolated
class OutsideCallsTest {
    private val meters = SimpleMeterRegistry()
    private val calls = OutsideCalls(meters)
    private val logger = LoggerFactory.getLogger(OutsideCalls::class.java) as Logger
    private val lines = ListAppender<ILoggingEvent>().also { it.start() }.also(logger::addAppender)

    @AfterEach
    fun detach() {
        logger.detachAppender(lines)
    }

    @Test
    fun `a call done is one INFO line with its fields`() {
        // when
        calls.record(call(OutsideCalls.Outcome.DONE, status = 200, externalId = "msg_1"))

        // then
        val line = lines.list.single()
        line.level shouldBe Level.INFO
        fieldsOf(line) shouldBe
            mapOf(
                "service" to "r2",
                "operation" to "head_object",
                "outcome" to "done",
                "status" to 200,
                "duration_ms" to 42L,
                "external_id" to "msg_1",
            )
    }

    @Test
    fun `a call that failed is one WARN line, without the fields it doesn't have`() {
        // when
        calls.record(call(OutsideCalls.Outcome.FAILED, status = null, externalId = null))

        // then
        val line = lines.list.single()
        line.level shouldBe Level.WARN
        fieldsOf(line).keys shouldBe setOf("service", "operation", "outcome", "duration_ms")
        fieldsOf(line)["outcome"] shouldBe "failed"
    }

    @Test
    fun `a call is timed by service, operation and outcome`() {
        // when
        calls.record(call(OutsideCalls.Outcome.DONE, status = 200, externalId = null))

        // then
        meters
            .find(OutsideCalls.NAME)
            .tags("service", "r2", "operation", "head_object", "outcome", "done")
            .timer()
            ?.count() shouldBe 1
    }

    private fun call(
        outcome: OutsideCalls.Outcome,
        status: Int?,
        externalId: String?,
    ) = OutsideCall("r2", "head_object", outcome, status, Duration.ofMillis(42), externalId)

    private fun fieldsOf(line: ILoggingEvent): Map<String, Any?> =
        line.keyValuePairs.orEmpty().associate { it.key to it.value }
}
