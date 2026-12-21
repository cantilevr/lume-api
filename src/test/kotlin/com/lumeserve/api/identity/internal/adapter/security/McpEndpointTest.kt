package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.DeclaredTestPermissions
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.mcp.ToolCalls
import com.lumeserve.api.platform.mcp.ToolResult
import com.lumeserve.api.platform.mcp.ToolSchemas
import com.lumeserve.api.platform.observability.RequestBoundary
import com.lumeserve.api.platform.security.AgentCalls
import com.lumeserve.api.platform.testing.McpTest
import com.lumeserve.api.platform.testing.fixtures.LogLines
import com.lumeserve.api.platform.testing.fixtures.module.TestTools
import com.lumeserve.api.platform.testing.fixtures.module.TestUseCases
import com.lumeserve.api.platform.testing.fixtures.text
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.parallel.Isolated
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@Import(
    IdentityFixtures::class,
    DeclaredTestPermissions::class,
    TestUseCases::class,
    TestTools::class,
)
class McpEndpointTest(
    client: RestTestClient,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val json: JsonMapper,
) : McpTest(client) {
    private val account = AccountId(UUID.randomUUID())
    private val token by lazy { agents.aConnection(account, people.anOwner(account)).access.value }

    @Nested
    inner class `On the 2026-07-28 protocol` {
        @Test
        fun `lists the account's tools, private to the caller for 5 minutes`() {
            // when
            val listed = listTools(token)

            // then
            namesOf(listed) shouldContainExactly
                listOf(TestTools.ADD_WIDGET, TestTools.BREAK_WIDGET, TestTools.WAIT_WIDGET)
            listed["cacheScope"] shouldBe "private"
            listed["ttlMs"] shouldBe 300_000
        }

        @Test
        fun `gives each tool its title, description, hints and its schemas`() {
            // when
            val listed = listTools(token)

            // then
            toolsOf(listed).first { it["name"] == TestTools.BREAK_WIDGET } shouldBe
                mapOf(
                    "name" to TestTools.BREAK_WIDGET,
                    "title" to "Break a widget",
                    "description" to "Always fails.",
                    "inputSchema" to committed(TestTools.BREAK_WIDGET, "input"),
                    "outputSchema" to committed(TestTools.BREAK_WIDGET, "output"),
                    "annotations" to
                        mapOf(
                            "readOnlyHint" to false,
                            "destructiveHint" to true,
                            "idempotentHint" to false,
                            "openWorldHint" to false,
                        ),
                )
        }

        @Test
        fun `gives a tool its input as written in mcp-tools json, with its own defs`() {
            // when
            val listed = listTools(token)

            // then
            toolsOf(listed).first { it["name"] == TestTools.ADD_WIDGET }["inputSchema"] shouldBe
                committed(TestTools.ADD_WIDGET, "input")
        }

        @Test
        fun `answers a call as structured content, and again as JSON text`() {
            // when
            val result = resultOf(sendCall(TestTools.ADD_WIDGET, WIDGET))

            // then
            result["isError"] shouldBe false
            val structured = result["structuredContent"].shouldNotBeNull()
            textOf(result) shouldBe structured
        }

        @Test
        fun `runs each call under a fresh UUIDv7 command id`() {
            // when
            val first = callTool(TestTools.ADD_WIDGET, WIDGET, token)
            val second = callTool(TestTools.ADD_WIDGET, WIDGET, token)

            // then
            val ids =
                listOf(
                    first,
                    second,
                ).map { UUID.fromString(answered(it)["commandId"] as String) }
            ids[0] shouldNotBe ids[1]
            ids.map { it.version() } shouldBe listOf(7, 7)
        }

        @Test
        fun `answers a refusal as a tool error with the endpoint's problem, also as text`() {
            // when
            val result = resultOf(sendCall(TestTools.ADD_WINE, emptyMap()))

            // then
            result["isError"] shouldBe true
            val problem = result["structuredContent"].shouldNotBeNull() as Map<*, *>
            problem["code"] shouldBe "product.off"
            problem["status"] shouldBe 403
            textOf(result) shouldBe problem
        }

        @Test
        fun `answers arguments that don't read with the field at fault`() {
            // when
            val result = callTool(TestTools.ADD_WIDGET, mapOf("count" to 2), token)

            // then
            refused(result) shouldBe
                problem(
                    400,
                    "request.malformed",
                    listOf(
                        mapOf(
                            "field" to "label",
                            "code" to "request.field.malformed",
                            "params" to emptyMap<String, Any>(),
                        ),
                    ),
                )
        }

        @Test
        fun `answers an argument the tool doesn't know as unknown`() {
            // when
            val result = callTool(TestTools.ADD_WIDGET, WIDGET + ("colour" to "red"), token)

            // then
            refused(result)["code"] shouldBe "request.invalid"
            refused(result)["errors"] shouldBe
                listOf(
                    mapOf(
                        "field" to "colour",
                        "code" to "request.field.unknown",
                        "params" to emptyMap<String, Any>(),
                    ),
                )
        }

        @Test
        fun `answers a failure as server error with the trace id, and nothing more`() {
            // when
            val result = callTool(TestTools.BREAK_WIDGET, emptyMap(), token)

            // then
            val problem = refused(result)
            problem["code"] shouldBe "server.error"
            problem.keys shouldContain "traceId"
            problem.keys shouldNotContain "detail"
        }

        @Test
        fun `keeps a refusal's retry after in its params`() {
            // when
            val result = callTool(TestTools.WAIT_WIDGET, emptyMap(), token)

            // then
            refused(result)["code"] shouldBe "request.too_many"
            refused(result)["params"] shouldBe mapOf("retryAfter" to 2)
        }

        @Test
        fun `answers an unknown tool as a JSON-RPC error`() {
            // when
            val response = sendCall("account_nothing", emptyMap())

            // then
            response.expectStatus().isBadRequest
            response
                .expectBody()
                .jsonPath(
                    "$.error.code",
                ).isEqualTo(-32602)
                .jsonPath("$.result")
                .doesNotExist()
        }
    }

    @Nested
    inner class `On an earlier protocol` {
        @Test
        fun `negotiates the client's version`() {
            // when
            val answer =
                resultOf(
                    legacy(
                        "initialize",
                        mapOf(
                            "protocolVersion" to "2025-11-25",
                            "capabilities" to emptyMap<String, Any>(),
                            "clientInfo" to mapOf("name" to "an agent", "version" to "1"),
                        ),
                    ),
                )

            // then
            answer["protocolVersion"] shouldBe "2025-11-25"
            answer["serverInfo"] shouldBe mapOf("name" to "lume", "version" to "0.0.0")
            answer["capabilities"] shouldBe mapOf("tools" to mapOf("listChanged" to false))
        }

        @Test
        fun `lists the account's tools, with no session`() {
            // when
            val response = legacy("tools/list", emptyMap())

            // then
            response.expectHeader().doesNotExist("Mcp-Session-Id")
            val listed = resultOf(response)
            namesOf(listed) shouldContainExactly
                listOf(TestTools.ADD_WIDGET, TestTools.BREAK_WIDGET, TestTools.WAIT_WIDGET)
            listed.keys shouldNotContain "ttlMs"
        }

        @Test
        fun `gives each tool its title, description, hints and its schemas`() {
            // when
            val listed = resultOf(legacy("tools/list", emptyMap()))

            // then
            toolsOf(listed).first { it["name"] == TestTools.BREAK_WIDGET } shouldBe
                mapOf(
                    "name" to TestTools.BREAK_WIDGET,
                    "title" to "Break a widget",
                    "description" to "Always fails.",
                    "inputSchema" to committed(TestTools.BREAK_WIDGET, "input"),
                    "outputSchema" to committed(TestTools.BREAK_WIDGET, "output"),
                    "annotations" to
                        mapOf(
                            "readOnlyHint" to false,
                            "destructiveHint" to true,
                            "idempotentHint" to false,
                            "openWorldHint" to false,
                        ),
                )
        }

        @Test
        fun `gives a tool its input as written in mcp-tools json, with its own defs`() {
            // when
            val listed = resultOf(legacy("tools/list", emptyMap()))

            // then
            toolsOf(listed).first { it["name"] == TestTools.ADD_WIDGET }["inputSchema"] shouldBe
                committed(TestTools.ADD_WIDGET, "input")
        }

        @Test
        fun `answers a call as structured content, and again as JSON text`() {
            // when
            val result =
                resultOf(legacy(CALL, mapOf("name" to TestTools.ADD_WIDGET, "arguments" to WIDGET)))

            // then
            result["isError"] shouldBe false
            val structured = result["structuredContent"].shouldNotBeNull() as Map<*, *>
            structured["commandId"].shouldNotBeNull()
            textOf(result) shouldBe structured
        }

        @Test
        fun `answers an unknown tool as a JSON-RPC error`() {
            // when
            val answer =
                rpcOf(
                    legacy(
                        CALL,
                        mapOf(
                            "name" to "account_nothing",
                            "arguments" to emptyMap<String, Any>(),
                        ),
                    ),
                )

            // then
            answer.keys shouldNotContain "result"
            (answer["error"] as Map<*, *>)["code"] shouldBe -32602
        }

        @Test
        fun `answers a refusal as the new protocol does`() {
            // when
            val result =
                toolResultOf(
                    legacy(
                        "tools/call",
                        mapOf(
                            "name" to TestTools.ADD_WINE,
                            "arguments" to emptyMap<String, Any>(),
                        ),
                    ),
                )

            // then
            refused(result)["code"] shouldBe "product.off"
        }
    }

    @Nested
    inner class `On the HTTP layer` {
        @Test
        fun `takes a call from any origin`() {
            // when
            val response =
                send(
                    LIST,
                    emptyMap(),
                    bearer(token).andThen { it.origin = "https://agent.example" },
                )

            // then
            namesOf(resultOf(response)) shouldContain TestTools.ADD_WIDGET
        }

        @ParameterizedTest
        @ValueSource(strings = ["GET", "DELETE"])
        fun `answers anything but a POST 405`(method: String) {
            // when
            val response =
                client
                    .method(HttpMethod.valueOf(method))
                    .uri(AgentCalls.MCP)
                    .headers(bearer(token))
                    .exchange()

            // then
            response.expectStatus().isEqualTo(405)
            response.expectHeader().valueEquals(HttpHeaders.ALLOW, "POST")
        }
    }

    @Nested
    @Isolated
    @ExtendWith(OutputCaptureExtension::class)
    inner class `Logging` {
        @Test
        fun `a call's line has the route and the tool, and a refusal its code`(
            output: CapturedOutput,
        ) {
            // when
            callTool(TestTools.ADD_WINE, emptyMap(), token)

            // then
            val line = LogLines.from(output, RequestBoundary::class.java.name).single()
            line.text("route") shouldBe AgentCalls.MCP
            line.text("tool") shouldBe TestTools.ADD_WINE
            line.text("code") shouldBe "product.off"
        }

        @Test
        fun `a failure is logged once`(output: CapturedOutput) {
            // when
            callTool(TestTools.BREAK_WIDGET, emptyMap(), token)

            // then
            LogLines.from(output, ToolCalls::class.java.name).shouldHaveSize(1)
            LogLines.of(output).filter { it.text("level") == "ERROR" }.shouldHaveSize(1)
        }
    }

    private fun sendCall(
        name: String,
        arguments: Map<String, Any?>,
    ) = send(CALL, mapOf("name" to name, "arguments" to arguments), bearer(token), name)

    private fun legacy(
        method: String,
        params: Map<String, Any?>,
    ): RestTestClient.ResponseSpec =
        client
            .post()
            .uri(AgentCalls.MCP)
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
            .headers(bearer(token))
            .header(PROTOCOL_VERSION, "2025-11-25")
            .body(mapOf("jsonrpc" to "2.0", "id" to 1, "method" to method, "params" to params))
            .exchange()

    private fun toolsOf(listed: Map<String, Any?>): List<Map<*, *>> =
        (listed["tools"] as List<*>).map { it as Map<*, *> }

    private fun committed(
        tool: String,
        part: String,
    ): Any? {
        val files =
            PathMatchingResourcePatternResolver()
                .getResources(
                    "classpath*:${ToolSchemas.FILE}",
                ).map { resource ->
                    resource.inputStream.use { json.readValue(it, Map::class.java) }
                }
        return (files.firstNotNullOf { it[tool] } as Map<*, *>)[part]
    }

    private fun namesOf(listed: Map<String, Any?>) = toolsOf(listed).map { it["name"] }

    private fun textOf(result: Map<String, Any?>): Any? {
        val content = (result["content"] as List<*>).single() as Map<*, *>
        content["type"] shouldBe "text"
        return json.readValue(content["text"] as String, Map::class.java)
    }

    private fun answered(result: ToolResult): Map<String, Any?> =
        result.shouldBeInstanceOf<ToolResult.Answered>().structured

    private fun refused(result: ToolResult): Map<String, Any?> =
        result.shouldBeInstanceOf<ToolResult.Refused>().problem

    private fun problem(
        status: Int,
        code: String,
        errors: List<Map<String, Any?>>,
    ): Map<String, Any?> =
        mapOf(
            "title" to "Bad Request",
            "status" to status,
            "code" to code,
            "params" to emptyMap<String, Any>(),
            "errors" to errors,
        )

    private companion object {
        val WIDGET = mapOf("label" to "a widget")
    }
}
