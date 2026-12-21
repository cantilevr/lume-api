package com.lumeserve.api.platform.mcp

import io.swagger.v3.oas.annotations.media.Schema
import kotlin.reflect.KClass
import kotlin.reflect.KType

abstract class ToolDefinition<I : Any>(
    val name: String,
    val title: String,
    val description: String,
    val input: KClass<I>,
    val output: KType,
    val sends: KClass<*>,
    val hints: ToolHints,
) {
    protected abstract fun run(input: I): Any

    fun call(input: Any): Any = run(this.input.java.cast(input))
}

data class ToolHints(
    val readOnly: Boolean,
    val destructive: Boolean = false,
    val idempotent: Boolean = false,
)

@Schema(types = ["object"])
data object NoInput

@Schema(types = ["object"])
data object NoOutput

sealed interface ToolResult {
    data class Answered(
        val structured: Map<String, Any?>,
    ) : ToolResult

    data class Refused(
        val problem: Map<String, Any?>,
    ) : ToolResult
}
