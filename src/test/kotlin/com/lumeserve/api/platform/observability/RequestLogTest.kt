package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.LeakingController
import com.lumeserve.api.platform.testing.fixtures.LogLines
import com.lumeserve.api.platform.testing.fixtures.RefusingController
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.text
import com.lumeserve.api.platform.web.Http
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import tools.jackson.databind.JsonNode
import java.net.http.HttpResponse
import java.util.UUID

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(
    CallController::class,
    RefusingController::class,
    LeakingController::class,
    TestDatabase::class,
)
@ExtendWith(OutputCaptureExtension::class)
class RequestLogTest(
    @LocalServerPort port: Int,
) {
    private val http = Http(port)

    @Test
    fun `a request writes one line with its route, status, actor and trace id`(
        output: CapturedOutput,
    ) {
        // when
        val response = http.get("/fixture/things/${UUID.randomUUID()}")

        // then
        val line = requestLines(output, response).single()
        line.text("method") shouldBe "GET"
        line.text("route") shouldBe "/fixture/things/{id}"
        line["status"].asInt() shouldBe 200
        line.text("actor") shouldBe "anonymous"
        line.has("duration_ms") shouldBe true
        line.has("code") shouldBe false
    }

    @Test
    fun `a refused request's line carries its code`(output: CapturedOutput) {
        // when
        val response = http.post("/fixture/things", "{not json")

        // then
        val line = requestLines(output, response).single()
        line["status"].asInt() shouldBe 400
        line.text("code") shouldBe "request.malformed"
    }

    @Test
    fun `a request the call filter refuses still writes its line`(output: CapturedOutput) {
        // when
        val response = http.get("/fixture/call", mapOf("Idempotency-Key" to "not-a-uuid"))

        // then
        val line = requestLines(output, response).single()
        line["status"].asInt() shouldBe 400
        line.text("code") shouldBe "request.idempotency_key.invalid"
        line.text("route").shouldBeNull()
    }

    @Test
    fun `emails and phone numbers in a line are masked`(output: CapturedOutput) {
        // when
        val response = http.get("/fixture/leak/${UUID.randomUUID()}")

        // then
        val lines = linesOf(output, response)
        lines shouldHaveSize 3
        lines.forEach {
            it.toString() shouldNotContain LeakingController.EMAIL
            it.toString() shouldNotContain LeakingController.PHONE_DIGITS
        }
        lines
            .single { it.text("level") == "INFO" && it.text("logger_name") == LEAKER }
            .text("message") shouldContain "Saw *** and ***"
        lines
            .single { it.text("level") == "ERROR" }
            .text("stack_trace") shouldContain "Key (email)=(***) with phone ***"
    }

    @Test
    fun `health checks write no line`(output: CapturedOutput) {
        // when
        http.get("/health")

        // then
        LogLines.from(output, REQUEST_LOG).shouldBeEmpty()
    }

    private fun linesOf(
        output: CapturedOutput,
        response: HttpResponse<String>,
    ): List<JsonNode> {
        val traceId = response.headers().firstValue(TraceIdFilter.HEADER).orElseThrow()
        return LogLines.of(output).filter { it.text("trace_id") == traceId }
    }

    private fun requestLines(
        output: CapturedOutput,
        response: HttpResponse<String>,
    ): List<JsonNode> = linesOf(output, response).filter { it.text("logger_name") == REQUEST_LOG }

    private companion object {
        val REQUEST_LOG: String = RequestLogFilter::class.java.name
        val LEAKER: String = LeakingController::class.java.name
    }
}
