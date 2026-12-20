package com.lumeserve.api.platform.mcp

import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.AgentCalls
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.web.OpenApiConfig
import com.lumeserve.api.shared.AccountId
import io.modelcontextprotocol.json.McpJsonMapper
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper
import io.modelcontextprotocol.json.schema.JsonSchemaValidator
import io.modelcontextprotocol.json.schema.JsonSchemaValidator.ValidationResponse
import io.modelcontextprotocol.modern.McpHttp
import io.modelcontextprotocol.modern.McpSchema.CacheScope
import io.modelcontextprotocol.modern.McpSchema.CallToolRequest
import io.modelcontextprotocol.modern.server.McpRequestContext
import io.modelcontextprotocol.modern.server.McpServer
import io.modelcontextprotocol.modern.server.McpSyncResponse
import io.modelcontextprotocol.modern.server.feature.McpSyncTool
import io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository
import io.modelcontextprotocol.modern.server.feature.ToolsFeature
import io.modelcontextprotocol.modern.server.feature.ToolsPage
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification
import io.modelcontextprotocol.server.McpStatelessSyncServer
import io.modelcontextprotocol.server.transport.ServerHttpHeaderValidator
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcModernServerTransport
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.web.servlet.function.RequestPredicates
import org.springframework.web.servlet.function.RouterFunction
import org.springframework.web.servlet.function.RouterFunctions
import org.springframework.web.servlet.function.ServerResponse
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import io.modelcontextprotocol.modern.McpSchema as Modern
import io.modelcontextprotocol.server.McpServer as LegacyServer
import io.modelcontextprotocol.spec.McpSchema as Legacy

@Configuration
class McpConfig {
    @Bean
    fun mcpServer(
        registry: ToolRegistry,
        calls: ToolCalls,
        json: JsonMapper,
    ): McpServer {
        val mapper = JacksonMcpJsonMapper(json)
        val tools =
            registry.tools.associate {
                it.name to
                    McpSyncTool.of(modernTool(it), modernCall(calls, mapper))
            }
        val repository =
            object : McpSyncToolRepository {
                override fun list(
                    ctx: McpRequestContext,
                    cursor: String?,
                ): ToolsPage =
                    ToolsPage(
                        registry
                            .listFor(
                                agentAccount(),
                            ).map { tools.getValue(it.name).definition() },
                        null,
                        LIST_TTL.toMillis(),
                        CacheScope.PRIVATE,
                    )

                override fun find(
                    ctx: McpRequestContext,
                    name: String,
                ): McpSyncTool? = tools[name]
            }
        return McpServer
            .builder()
            .serverInfo(Modern.Implementation.builder(NAME, OpenApiConfig.VERSION).build())
            .jsonMapper(mapper)
            .feature(ToolsFeature.ofSync(repository, mapper, AcceptAll, 0L, CacheScope.PRIVATE))
            .build()
    }

    @Bean
    fun legacyMcpTransport(json: JsonMapper): WebMvcStatelessServerTransport =
        WebMvcStatelessServerTransport
            .builder()
            .jsonMapper(JacksonMcpJsonMapper(json))
            .messageEndpoint(AgentCalls.MCP)
            .build()

    @Bean
    fun legacyMcpServer(
        transport: WebMvcStatelessServerTransport,
        registry: ToolRegistry,
        calls: ToolCalls,
        json: JsonMapper,
    ): McpStatelessSyncServer =
        LegacyServer
            .sync(transport)
            .serverInfo(NAME, OpenApiConfig.VERSION)
            .capabilities(
                Legacy.ServerCapabilities
                    .builder()
                    .tools(false)
                    .build(),
            ).jsonMapper(JacksonMcpJsonMapper(json))
            .jsonSchemaValidator(AcceptAll)
            .validateToolInputs(false)
            .immediateExecution(true)
            .tools(
                registry.tools.map { legacySpecification(it, calls, JacksonMcpJsonMapper(json)) },
            ).addToolFilter { _, tool ->
                registry.listFor(agentAccount()).any { it.name == tool.name() }
            }.build()

    @Bean
    fun mcpRoutes(
        server: McpServer,
        legacy: WebMvcStatelessServerTransport,
        @Suppress("UNUSED_PARAMETER") legacyServer: McpStatelessSyncServer,
        json: JsonMapper,
    ): RouterFunction<ServerResponse> {
        val modern =
            WebMvcModernServerTransport
                .builder(server)
                .jsonMapper(JacksonMcpJsonMapper(json))
                .messageEndpoint(AgentCalls.MCP)
                .httpHeaderValidator(ServerHttpHeaderValidator.NOOP)
                .build()
                .routerFunction
        val speaksModern =
            RequestPredicates.headers {
                it.firstHeader(McpHttp.Headers.MCP_METHOD) !=
                    null
            }
        return RouterFunctions
            .nest(speaksModern, modern)
            .and(
                RouterFunctions.nest(
                    RequestPredicates.method(HttpMethod.POST),
                    legacy.routerFunction,
                ),
            ).and(modern)
    }

    private fun modernTool(tool: ToolDefinition<*>): Modern.Tool =
        Modern.Tool
            .builder(tool.name, BARE_OBJECT)
            .title(tool.title)
            .description(tool.description)
            .annotations(
                Modern.ToolAnnotations
                    .builder()
                    .readOnlyHint(tool.hints.readOnly)
                    .destructiveHint(tool.hints.destructive)
                    .idempotentHint(tool.hints.idempotent)
                    .openWorldHint(false)
                    .build(),
            ).build()

    private fun modernCall(
        calls: ToolCalls,
        mapper: McpJsonMapper,
    ) = McpSyncTool.Handler { _, request: CallToolRequest ->
        McpSyncResponse.result(
            when (val result = calls.call(request.name(), request.arguments().orEmpty())) {
                is ToolResult.Answered -> {
                    modernResult(
                        result.structured,
                        isError = false,
                        mapper,
                    )
                }

                is ToolResult.Refused -> {
                    modernResult(result.problem, isError = true, mapper)
                }
            },
        )
    }

    private fun modernResult(
        structured: Map<String, Any?>,
        isError: Boolean,
        mapper: McpJsonMapper,
    ): Modern.CallToolResult =
        Modern.CallToolResult
            .builder()
            .addContent(Modern.TextContent.builder(mapper.writeValueAsString(structured)).build())
            .structuredContent(structured)
            .isError(isError)
            .build()

    private fun legacySpecification(
        tool: ToolDefinition<*>,
        calls: ToolCalls,
        mapper: McpJsonMapper,
    ): SyncToolSpecification =
        SyncToolSpecification
            .builder()
            .tool(
                Legacy.Tool
                    .builder(tool.name, BARE_OBJECT)
                    .title(tool.title)
                    .description(tool.description)
                    .annotations(
                        Legacy.ToolAnnotations(
                            tool.title,
                            tool.hints.readOnly,
                            tool.hints.destructive,
                            tool.hints.idempotent,
                            false,
                            null,
                        ),
                    ).build(),
            ).callHandler { _, request ->
                when (val result = calls.call(request.name(), request.arguments().orEmpty())) {
                    is ToolResult.Answered -> {
                        legacyResult(
                            result.structured,
                            isError = false,
                            mapper,
                        )
                    }

                    is ToolResult.Refused -> {
                        legacyResult(result.problem, isError = true, mapper)
                    }
                }
            }.build()

    private fun legacyResult(
        structured: Map<String, Any?>,
        isError: Boolean,
        mapper: McpJsonMapper,
    ): Legacy.CallToolResult =
        Legacy.CallToolResult
            .builder()
            .addTextContent(mapper.writeValueAsString(structured))
            .structuredContent(structured)
            .isError(isError)
            .build()

    private fun agentAccount(): AccountId {
        val actor = CurrentCall.get().actor
        check(actor is AgentActor) { "The tools were listed for $actor, not an agent" }
        return actor.account
    }

    private object AcceptAll : JsonSchemaValidator {
        override fun validate(
            schema: Map<String, Any>,
            structuredContent: Any,
        ): ValidationResponse = ValidationResponse.asValid(null)
    }

    private companion object {
        const val NAME = "lume"
        val LIST_TTL: Duration = Duration.ofMinutes(5)
        val BARE_OBJECT: Map<String, Any> = mapOf("type" to "object")
    }
}
