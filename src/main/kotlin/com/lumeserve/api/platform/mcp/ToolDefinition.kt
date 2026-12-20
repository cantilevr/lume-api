package com.lumeserve.api.platform.mcp

import io.swagger.v3.oas.annotations.media.Schema
import kotlin.reflect.KClass
import kotlin.reflect.KType

interface ToolDeclarations {
    val tools: List<ToolDefinition<*>>
}

class ToolDefinition<I : Any>(
    val name: String,
    val title: String,
    val description: String,
    val input: KClass<I>,
    val output: KType,
    val sends: KClass<*>,
    val hints: ToolHints,
    private val run: (I) -> Any,
) {
    fun call(input: Any): Any = run(this.input.java.cast(input))
}

data class ToolHints(
    val readOnly: Boolean,
    val destructive: Boolean = false,
    val idempotent: Boolean = false,
)

@Schema(types = ["object"])
data object NoInput

sealed interface ToolResult {
    data class Answered(
        val structured: Map<String, Any?>,
    ) : ToolResult

    data class Refused(
        val problem: Map<String, Any?>,
    ) : ToolResult
}
