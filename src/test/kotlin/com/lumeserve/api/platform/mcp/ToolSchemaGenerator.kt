package com.lumeserve.api.platform.mcp

import com.lumeserve.api.platform.web.ValueSchemas
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverters
import io.swagger.v3.core.util.Json31
import io.swagger.v3.oas.models.Components
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode
import tools.jackson.databind.node.StringNode
import kotlin.reflect.KType
import kotlin.reflect.full.starProjectedType
import kotlin.reflect.jvm.javaType

class ToolSchemaGenerator(
    spec: JsonNode,
    private val json: JsonMapper,
) {
    private val components: JsonNode = spec.path("components").path("schemas")

    fun schemasOf(tools: List<ToolDefinition<*>>): ObjectNode {
        val file = json.createObjectNode()
        tools.sortedBy { it.name }.forEach { tool ->
            file.putObject(tool.name).apply {
                set("input", schemaOf(tool.input.starProjectedType))
                set("output", schemaOf(tool.output))
            }
        }
        return file
    }

    fun schemaOf(type: KType): ObjectNode {
        val resolved =
            ModelConverters
                .getInstance(true)
                .resolveAsResolvedSchema(AnnotatedType(type.javaType).resolveAsRef(true))
        ValueSchemas.writeListsAsRefs(resolved.referencedSchemas.values)
        val models =
            resolved.referencedSchemas.mapValues {
                json.readTree(Json31.mapper().writeValueAsString(it.value))
            }
        val root =
            checkNotNull(
                models[nameOf(resolved.schema.`$ref`)],
            ) { "$type has no model" }
        val defs = linkedMapOf<String, JsonNode>()
        val schema = rewritten(root, models, defs) as ObjectNode
        if (defs.isNotEmpty()) schema.putObject(DEFS).setAll(defs.toSortedMap())
        return schema
    }

    private fun rewritten(
        node: JsonNode,
        models: Map<String, JsonNode>,
        defs: MutableMap<String, JsonNode>,
    ): JsonNode {
        val copy = node.deepCopy()
        copy.findParents(REF).forEach { parent ->
            parent as ObjectNode
            val name = nameOf(parent.get(REF).asString())
            parent.set(REF, StringNode.valueOf("#/$DEFS/$name"))
            if (name !in defs) {
                val component =
                    checkNotNull(
                        models[name] ?: components.get(name),
                    ) { "No schema is named $name" }
                defs[name] = component
                defs[name] = rewritten(component, models, defs)
            }
        }
        return copy
    }

    private fun nameOf(ref: String?): String {
        checkNotNull(ref) { "Not a reference" }
        check(ref.startsWith(Components.COMPONENTS_SCHEMAS_REF)) { "$ref isn't a component's" }
        return ref.removePrefix(Components.COMPONENTS_SCHEMAS_REF)
    }

    companion object {
        const val DEFS = "\$defs"
        const val REF = "\$ref"
    }
}
