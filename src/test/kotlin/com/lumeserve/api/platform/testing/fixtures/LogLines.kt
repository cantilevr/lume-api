package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.observability.RequestBoundary
import org.awaitility.Awaitility.await
import org.springframework.boot.test.system.CapturedOutput
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Duration

object LogLines {
    private val json = JsonMapper.builder().build()
    private val BOUNDARY: String = RequestBoundary::class.java.name
    private val WAIT: Duration = Duration.ofSeconds(10)

    fun of(output: CapturedOutput): List<JsonNode> =
        output.out
            .lineSequence()
            .filter { it.startsWith("{\"@timestamp\"") }
            .map { json.readTree(it) }
            .toList()

    fun from(
        output: CapturedOutput,
        logger: String,
    ): List<JsonNode> = of(output).filter { it.text("logger_name") == logger }

    // RequestBoundary writes a request's line after its answer is sent, so a client can read the
    // output before it's there; it's the request's last line, so waiting for it waits for them all.
    fun afterRequest(
        output: CapturedOutput,
        traceId: String? = null,
    ): List<JsonNode> {
        await().atMost(WAIT).until { of(output).any { it.isRequestLine(traceId) } }
        return of(output).filter { traceId == null || it.text("trace_id") == traceId }
    }

    fun requestLine(
        output: CapturedOutput,
        traceId: String? = null,
    ): JsonNode = afterRequest(output, traceId).single { it.isRequestLine(traceId) }

    private fun JsonNode.isRequestLine(traceId: String?): Boolean =
        text("logger_name") == BOUNDARY &&
            text("level") == "INFO" &&
            (traceId == null || text("trace_id") == traceId)
}

fun JsonNode.text(field: String): String? = get(field)?.asString()
