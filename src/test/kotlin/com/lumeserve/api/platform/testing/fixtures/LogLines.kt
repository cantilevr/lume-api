package com.lumeserve.api.platform.testing.fixtures

import org.springframework.boot.test.system.CapturedOutput
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

object LogLines {
    private val json = JsonMapper.builder().build()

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
}

fun JsonNode.text(field: String): String? = get(field)?.asString()
