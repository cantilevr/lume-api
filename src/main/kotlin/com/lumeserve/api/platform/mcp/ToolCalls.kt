package com.lumeserve.api.platform.mcp

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Problem
import com.lumeserve.api.platform.error.Problems
import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.observability.LogContext
import com.lumeserve.api.platform.observability.LogField
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.shared.InvalidValue
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import tools.jackson.core.JacksonException
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration

@Component
class ToolCalls(
    private val registry: ToolRegistry,
    private val json: JsonMapper,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(ToolCalls::class.java)

    fun call(
        name: String,
        arguments: Map<String, Any?>,
    ): ToolResult {
        val call = CurrentCall.get()
        check(call.actor is AgentActor) { "Tool $name was called by ${call.actor}, not an agent" }
        val tool = checkNotNull(registry.find(name)) { "No tool is named $name" }
        LogContext.put(LogField.TOOL, name)
        val input =
            try {
                json.readValue(json.writeValueAsBytes(arguments), tool.input.java)
            } catch (unreadable: JacksonException) {
                return refused(Problems.unreadable(unreadable))
            }
        return answer(call, tool, input)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun answer(
        call: CurrentCall,
        tool: ToolDefinition<*>,
        input: Any,
    ): ToolResult =
        try {
            val output = call.copy(commandId = CommandId.new(clock)).around { tool.call(input) }
            ToolResult.Answered(json.convertValue(output, OBJECT))
        } catch (refusal: Refusal) {
            refused(Problems.of(refusal), (refusal as? TryLater)?.retryAfter)
        } catch (value: InvalidValue) {
            refused(Problems.of(value))
        } catch (failure: Exception) {
            log.error("Unexpected failure", failure)
            refused(
                Problems.of(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    ErrorCode(PlatformErrors.SERVER_ERROR),
                ),
            )
        }

    private fun refused(
        problem: Problem,
        retryAfter: Duration? = null,
    ): ToolResult.Refused {
        val body = checkNotNull(problem.body)
        retryAfter?.let {
            val params = body.properties.orEmpty()["params"] as Map<*, *>
            body.setProperty("params", params + (RETRY_AFTER to TryLater.wholeSeconds(it)))
        }
        val request =
            (RequestContextHolder.getRequestAttributes() as ServletRequestAttributes)
                .request
        Problems.stamp(request, body)
        return ToolResult.Refused(json.convertValue(body, OBJECT))
    }

    private companion object {
        const val RETRY_AFTER = "retryAfter"
        val OBJECT = object : TypeReference<Map<String, Any?>>() {}
    }
}
