package com.lumeserve.api.platform.testing

import com.lumeserve.api.platform.mcp.ToolResult
import com.lumeserve.api.platform.mcp.ToolSchemas
import com.lumeserve.api.platform.security.AgentCalls
import io.kotest.matchers.nulls.shouldNotBeNull
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody
import tools.jackson.databind.json.JsonMapper
import java.util.function.Consumer

open class McpTest(
    client: RestTestClient,
) : WebTest(client) {
    fun callTool(
        name: String,
        arguments: Map<String, Any?>,
        token: String,
    ): ToolResult =
        toolResultOf(
            send(CALL, mapOf("name" to name, "arguments" to arguments), bearer(token), name),
        )

    fun listTools(token: String): Map<String, Any?> =
        resultOf(send(LIST, emptyMap(), bearer(token)))

    fun send(
        method: String,
        params: Map<String, Any?>,
        credentials: Consumer<HttpHeaders>,
        name: String? = null,
    ): RestTestClient.ResponseSpec =
        client
            .post()
            .uri(AgentCalls.MCP)
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
            .headers(credentials)
            .headers {
                it.set(METHOD, method)
                it.set(PROTOCOL_VERSION, VERSION)
                name?.let { value -> it.set(NAME, value) }
            }.body(
                mapOf(
                    "jsonrpc" to "2.0",
                    "id" to 1,
                    "method" to method,
                    "params" to params + ("_meta" to META),
                ),
            ).exchange()

    fun committed(
        tool: String,
        part: String,
    ): Any? {
        val files =
            PathMatchingResourcePatternResolver()
                .getResources("classpath*:${ToolSchemas.FILE}")
                .map { resource ->
                    resource.inputStream.use { schemas.readValue(it, Map::class.java) }
                }
        return (files.firstNotNullOf { it[tool] } as Map<*, *>)[part]
    }

    fun bearer(token: String): Consumer<HttpHeaders> = Consumer { it.setBearerAuth(token) }

    fun toolResultOf(response: RestTestClient.ResponseSpec): ToolResult {
        val result = resultOf(response)

        @Suppress("UNCHECKED_CAST")
        val structured = result["structuredContent"].shouldNotBeNull() as Map<String, Any?>
        val error = result["isError"] == true
        return if (error) ToolResult.Refused(structured) else ToolResult.Answered(structured)
    }

    fun resultOf(response: RestTestClient.ResponseSpec): Map<String, Any?> {
        @Suppress("UNCHECKED_CAST")
        return rpcOf(response)["result"].shouldNotBeNull() as Map<String, Any?>
    }

    fun rpcOf(response: RestTestClient.ResponseSpec): Map<String, Any?> =
        response
            .expectStatus()
            .isOk
            .expectBody<Map<String, Any?>>()
            .returnResult()
            .responseBody
            .shouldNotBeNull()

    companion object {
        private val schemas = JsonMapper.builder().build()
        const val CALL = "tools/call"
        const val LIST = "tools/list"
        const val VERSION = "2026-07-28"
        const val METHOD = "Mcp-Method"
        const val NAME = "Mcp-Name"
        const val PROTOCOL_VERSION = "MCP-Protocol-Version"
        val META: Map<String, Any?> =
            mapOf(
                "io.modelcontextprotocol/protocolVersion" to VERSION,
                "io.modelcontextprotocol/clientCapabilities" to emptyMap<String, Any?>(),
            )
    }
}
