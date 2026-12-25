package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.LeakingController
import com.lumeserve.api.platform.testing.fixtures.LogLines
import com.lumeserve.api.platform.testing.fixtures.MdcProbe
import com.lumeserve.api.platform.testing.fixtures.ThrowingFilter
import com.lumeserve.api.platform.testing.fixtures.WebFixtures
import com.lumeserve.api.platform.testing.fixtures.text
import com.lumeserve.api.platform.web.Http
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.http.HttpResponse
import java.util.UUID

@IntegrationTest
@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(WebFixtures::class)
@ExtendWith(OutputCaptureExtension::class)
@Isolated
class RequestBoundaryTest(
    @LocalServerPort port: Int,
    private val probe: MdcProbe,
) {
    private val http = Http(port)
    private val json = JsonMapper.builder().build()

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
    fun `a request the call filter refuses still writes its line, with its actor`(
        output: CapturedOutput,
    ) {
        // when
        val response = http.get("/fixture/call", mapOf("Idempotency-Key" to "not-a-uuid"))

        // then
        val line = requestLines(output, response).single()
        line["status"].asInt() shouldBe 400
        line.text("code") shouldBe "request.idempotency_key.invalid"
        line.text("actor") shouldBe "anonymous"
        line.text("route").shouldBeNull()
    }

    @Test
    fun `a path no route matches has no route on its line`(output: CapturedOutput) {
        // when
        val response = http.get("/fixture/nowhere")

        // then
        val line = requestLines(output, response).single()
        line["status"].asInt() shouldBe 404
        line.text("route").shouldBeNull()
    }

    @Test
    fun `an unexpected failure in a controller is one error and a 500 line`(
        output: CapturedOutput,
    ) {
        // when
        val response = http.get("/fixture/boom")

        // then
        val lines = linesOf(output, response)
        lines.filter { it.text("level") == "ERROR" } shouldHaveSize 1
        lines
            .single { it.text("logger_name") == BOUNDARY && it.text("level") == "INFO" }["status"]
            .asInt() shouldBe 500
    }

    @Test
    fun `a failure escaping a filter is answered as a 500 problem with its reference`(
        output: CapturedOutput,
    ) {
        // when
        val response = http.get(ThrowingFilter.PATH)

        // then
        response.statusCode() shouldBe 500
        val body = json.readTree(response.body())
        body.text("code") shouldBe "server.error"
        body.text("traceId") shouldBe traceIdOf(response)
        val lines = linesOf(output, response)
        lines.filter { it.text("level") == "ERROR" } shouldHaveSize 1
        val line = lines.single { it.text("logger_name") == BOUNDARY && it.text("level") == "INFO" }
        line["status"].asInt() shouldBe 500
        line.text("code") shouldBe "server.error"
        lines.forEach { it.toString() shouldNotContain LeakingController.EMAIL }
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
    fun `health checks write no line and leave nothing in the context`(output: CapturedOutput) {
        // when
        http.get("/health")

        // then
        LogLines.from(output, BOUNDARY).shouldBeEmpty()
        probe.leftAfter.getValue("/health").shouldBeEmpty()
    }

    private fun traceIdOf(response: HttpResponse<String>): String =
        response.headers().firstValue(TraceIdFilter.HEADER).orElseThrow()

    private fun linesOf(
        output: CapturedOutput,
        response: HttpResponse<String>,
    ): List<JsonNode> = LogLines.afterRequest(output, traceIdOf(response))

    private fun requestLines(
        output: CapturedOutput,
        response: HttpResponse<String>,
    ): List<JsonNode> = linesOf(output, response).filter { it.text("logger_name") == BOUNDARY }

    private companion object {
        val BOUNDARY: String = RequestBoundary::class.java.name
        val LEAKER: String = LeakingController::class.java.name
    }
}
