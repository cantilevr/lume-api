package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.LeakingController
import com.lumeserve.api.platform.testing.fixtures.RefusingController
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.text
import com.lumeserve.api.platform.web.Http
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import tools.jackson.databind.json.JsonMapper
import java.net.http.HttpResponse
import java.util.UUID

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(
    CallController::class,
    RefusingController::class,
    LeakingController::class,
    TestDatabase::class,
)
class TraceIdTest(
    @LocalServerPort port: Int,
) {
    private val http = Http(port)
    private val json = JsonMapper.builder().build()

    @Test
    fun `every response carries its trace id, answered or refused`() {
        // when
        val responses =
            listOf(
                http.get("/fixture/things/${UUID.randomUUID()}"),
                http.get("/fixture/nowhere"),
                http.get("/fixture/call", mapOf("Idempotency-Key" to "not-a-uuid")),
                http.get("/fixture/boom"),
            )

        // then
        responses.map { it.statusCode() } shouldBe listOf(200, 404, 400, 500)
        responses.forEach { traceIdOf(it) shouldMatch TRACE_ID }
    }

    @Test
    fun `an incoming traceparent isn't continued`() {
        // given
        val theirs = "4bf92f3577b34da6a3ce929d0e0e4736"

        // when
        val response =
            http.get(
                "/fixture/things/${UUID.randomUUID()}",
                mapOf("traceparent" to "00-$theirs-00f067aa0ba902b7-01"),
            )

        // then
        traceIdOf(response) shouldMatch TRACE_ID
        traceIdOf(response) shouldNotBe theirs
    }

    @Test
    fun `a 500's body shows the trace id as its reference`() {
        // when
        val response = http.get("/fixture/boom")

        // then
        response.statusCode() shouldBe 500
        json.readTree(response.body()).text("traceId") shouldBe traceIdOf(response)
    }

    @Test
    fun `a 503's body shows it too`() {
        // when
        val response = http.get("/fixture/busy")

        // then
        response.statusCode() shouldBe 503
        json.readTree(response.body()).text("traceId") shouldBe traceIdOf(response)
    }

    @Test
    fun `a refusal's body has no trace id`() {
        // when
        val response = http.post("/fixture/things", "{not json")

        // then
        response.statusCode() shouldBe 400
        json.readTree(response.body()).has("traceId") shouldBe false
    }

    private fun traceIdOf(response: HttpResponse<String>): String =
        response.headers().firstValue(TraceIdFilter.HEADER).orElseThrow()

    private companion object {
        val TRACE_ID = Regex("[0-9a-f]{32}")
    }
}
