package com.lumeserve.api.platform.web

import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.core.util.Json
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.media.ObjectSchema
import io.swagger.v3.oas.models.media.Schema
import org.springframework.stereotype.Component
import kotlin.reflect.KProperty1
import kotlin.reflect.KType
import kotlin.reflect.full.isSubclassOf
import kotlin.reflect.full.memberProperties
import kotlin.reflect.jvm.jvmErasure

@Component
class TranslatedTextSchemas : ModelConverter {
    override fun resolve(
        type: AnnotatedType?,
        context: ModelConverterContext?,
        chain: Iterator<ModelConverter>,
    ): Schema<*>? {
        if (type?.type == null || context == null || !chain.hasNext()) return null
        return chain.next().resolve(type, context, chain).also { schema ->
            val texts = textsOf(Json.mapper().constructType(type.type).rawClass)
            if (texts.isNotEmpty()) targetOf(schema, context)?.let { asMaps(it, texts) }
        }
    }

    private fun textsOf(type: Class<*>): List<KProperty1<out Any, *>> =
        if (type.isPrimitive || type.isArray || type.packageName.startsWith("java.")) {
            emptyList()
        } else {
            runCatching { type.kotlin.memberProperties }
                .getOrDefault(emptyList())
                .filter { isMap(it.returnType) }
        }

    private fun isMap(type: KType): Boolean =
        if (type.jvmErasure == Change::class) {
            type.arguments
                .single()
                .type
                ?.let(::isMap) == true
        } else {
            type.jvmErasure.isSubclassOf(Map::class)
        }

    private fun targetOf(
        schema: Schema<*>?,
        context: ModelConverterContext,
    ): Schema<*>? {
        val ref = schema?.`$ref` ?: return schema
        return context.definedModels[ref.removePrefix(Components.COMPONENTS_SCHEMAS_REF)]
    }

    private fun asMaps(
        model: Schema<*>,
        texts: List<KProperty1<out Any, *>>,
    ) {
        texts.forEach { text ->
            model.properties?.computeIfPresent(text.name) { _, property -> asMap(property) }
        }
    }

    private fun asMap(property: Schema<*>): Schema<*> {
        val ref = property.`$ref`
        return when {
            ref != null -> ObjectSchema().additionalProperties(Schema<Any>().`$ref`(ref))
            property.oneOf != null -> property.also { it.oneOf = it.oneOf.map(::asMap) }
            else -> property
        }
    }
}
