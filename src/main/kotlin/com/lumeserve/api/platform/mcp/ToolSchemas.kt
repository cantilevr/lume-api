package com.lumeserve.api.platform.mcp

import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.stereotype.Component
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

@Component
class ToolSchemas(
    json: JsonMapper,
) {
    private val schemas: Map<String, Schemas> =
        PathMatchingResourcePatternResolver()
            .getResources("classpath*:$FILE")
            .map { resource -> resource.inputStream.use { json.readValue(it, FILE_TYPE) } }
            .fold(emptyMap()) { all, file ->
                val shared = all.keys.intersect(file.keys).sorted()
                check(shared.isEmpty()) { "More than one $FILE holds the schemas of $shared" }
                all + file
            }

    fun inputOf(definition: ToolDefinition<*>): Map<String, Any> =
        schemas[definition.name]?.input ?: UNWRITTEN

    fun outputOf(definition: ToolDefinition<*>): Map<String, Any>? =
        schemas[definition.name]?.output

    data class Schemas(
        val input: Map<String, Any>,
        val output: Map<String, Any>,
    )

    companion object {
        const val FILE = "mcp-tools.json"
        private val UNWRITTEN: Map<String, Any> = mapOf("type" to "object")
        private val FILE_TYPE = object : TypeReference<Map<String, Schemas>>() {}
    }
}
