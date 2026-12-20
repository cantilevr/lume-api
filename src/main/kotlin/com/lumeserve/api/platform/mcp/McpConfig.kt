package com.lumeserve.api.platform.mcp

import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.AgentCalls
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.web.OpenApiConfig
import com.lumeserve.api.shared.AccountId
import io.modelcontextprotocol.common.McpTransportContext
import io.modelcontextprotocol.json.McpJsonMapper
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper
import io.modelcontextprotocol.json.schema.JsonSchemaValidator
import io.modelcontextprotocol.json.schema.JsonSchemaValidator.ValidationResponse
import io.modelcontextprotocol.modern.McpHttp
import io.modelcontextprotocol.modern.McpSchema.CacheScope
import io.modelcontextprotocol.modern.server.McpRequestContext
import io.modelcontextprotocol.modern.server.McpServer
import io.modelcontextprotocol.modern.server.McpSyncResponse
import io.modelcontextprotocol.modern.server.feature.McpSyncTool
import io.modelcontextprotocol.modern.server.feature.McpSyncToolRepository
import io.modelcontextprotocol.modern.server.feature.ToolsFeature
import io.modelcontextprotocol.modern.server.feature.ToolsPage
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification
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
        schemas: ToolSchemas,
        calls: ToolCalls,
        json: JsonMapper,
    ): McpServer {
        val mapper = JacksonMcpJsonMapper(json)
        val tools =
            registry.tools.associate {
                it.name to
                    McpSyncTool.of(modernTool(it, schemas), modernCall(calls, mapper))
            }
        val repository =
            object : McpSyncToolRepository {
                override fun list(
                    ctx: McpRequestContext,
                    cursor: String?,
                ): ToolsPage {
                    val listed = registry.listFor(agentAccount())
                    return ToolsPage.of(listed.map { tools.getValue(it.name).definition() })
                }

                override fun find(
                    ctx: McpRequestContext,
                    name: String,
                ): McpSyncTool? = tools[name]
            }
        return McpServer
            .builder()
            .serverInfo(Modern.Implementation.builder(NAME, OpenApiConfig.VERSION).build())
            .jsonMapper(mapper)
            .feature(
                ToolsFeature.ofSync(
                    repository,
                    mapper,
                    AcceptAll,
                    LIST_TTL.toMillis(),
                    CacheScope.PRIVATE,
                ),
            ).build()
    }

    @Bean
    fun mcpRoutes(
        server: McpServer,
        registry: ToolRegistry,
        schemas: ToolSchemas,
        calls: ToolCalls,
        json: JsonMapper,
    ): RouterFunction<ServerResponse> {
        val mapper = JacksonMcpJsonMapper(json)
        val modern =
            WebMvcModernServerTransport
                .builder(server)
                .jsonMapper(mapper)
                .messageEndpoint(AgentCalls.MCP)
                .httpHeaderValidator(ServerHttpHeaderValidator.NOOP)
                .build()
                .routerFunction
        val speaksModern =
            RequestPredicates.headers { it.firstHeader(McpHttp.Headers.MCP_METHOD) != null }
        val legacy = legacyRoutes(registry, schemas, calls, mapper)
        return RouterFunctions
            .nest(speaksModern, modern)
            .and(RouterFunctions.nest(RequestPredicates.method(HttpMethod.POST), legacy))
            .and(modern)
    }

    private fun legacyRoutes(
        registry: ToolRegistry,
        schemas: ToolSchemas,
        calls: ToolCalls,
        mapper: McpJsonMapper,
    ): RouterFunction<ServerResponse> {
        val transport =
            WebMvcStatelessServerTransport
                .builder()
                .jsonMapper(mapper)
                .messageEndpoint(AgentCalls.MCP)
                .contextExtractor {
                    val listed = lazy { registry.listFor(agentAccount()).map { it.name }.toSet() }
                    McpTransportContext.create(mapOf(LISTED to listed))
                }.build()
        LegacyServer
            .sync(transport)
            .serverInfo(NAME, OpenApiConfig.VERSION)
            .capabilities(
                Legacy.ServerCapabilities
                    .builder()
                    .tools(false)
                    .build(),
            ).jsonMapper(mapper)
            .jsonSchemaValidator(AcceptAll)
            .validateToolInputs(false)
            .immediateExecution(true)
            .tools(registry.tools.map { legacySpecification(it, schemas, calls, mapper) })
            .addToolFilter { context, tool ->
                val listed = (context.get(LISTED) as Lazy<*>).value as Set<*>
                tool.name() in listed
            }.build()
        return transport.routerFunction
    }

    private fun modernTool(
        tool: ToolDefinition<*>,
        schemas: ToolSchemas,
    ): Modern.Tool =
        Modern.Tool
            .builder(tool.name, schemas.inputOf(tool))
            .outputSchema(schemas.outputOf(tool))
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
    ) = McpSyncTool.Handler { _, request ->
        val result = calls.call(request.name(), request.arguments().orEmpty())
        val content = contentOf(result)
        val text = mapper.writeValueAsString(content)
        McpSyncResponse.result(
            Modern.CallToolResult
                .builder()
                .addContent(Modern.TextContent.builder(text).build())
                .structuredContent(content)
                .isError(result is ToolResult.Refused)
                .build(),
        )
    }

    private fun legacySpecification(
        tool: ToolDefinition<*>,
        schemas: ToolSchemas,
        calls: ToolCalls,
        mapper: McpJsonMapper,
    ): SyncToolSpecification =
        SyncToolSpecification
            .builder()
            .tool(
                Legacy.Tool
                    .builder(tool.name, schemas.inputOf(tool))
                    .outputSchema(schemas.outputOf(tool))
                    .title(tool.title)
                    .description(tool.description)
                    .annotations(
                        Legacy.ToolAnnotations(
                            null,
                            tool.hints.readOnly,
                            tool.hints.destructive,
                            tool.hints.idempotent,
                            false,
                            null,
                        ),
                    ).build(),
            ).callHandler { _, request ->
                val result = calls.call(request.name(), request.arguments().orEmpty())
                Legacy.CallToolResult
                    .builder()
                    .addTextContent(mapper.writeValueAsString(contentOf(result)))
                    .structuredContent(contentOf(result))
                    .isError(result is ToolResult.Refused)
                    .build()
            }.build()

    private fun contentOf(result: ToolResult): Map<String, Any?> =
        when (result) {
            is ToolResult.Answered -> result.structured
            is ToolResult.Refused -> result.problem
        }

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
        const val LISTED = "lume.listed"
        val LIST_TTL: Duration = Duration.ofMinutes(5)
    }
}
