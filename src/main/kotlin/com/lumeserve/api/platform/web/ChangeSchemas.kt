package com.lumeserve.api.platform.web

import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.core.util.Json
import io.swagger.v3.oas.models.media.Schema
import org.springframework.stereotype.Component
import kotlin.reflect.KProperty1
import kotlin.reflect.jvm.jvmErasure

@Component
class ChangeSchemas : ModelConverter {
    override fun resolve(
        type: AnnotatedType?,
        context: ModelConverterContext?,
        chain: Iterator<ModelConverter>,
    ): Schema<*>? {
        if (type?.type == null || context == null || !chain.hasNext()) return null
        val javaType = Json.mapper().constructType(type.type)
        return if (javaType.rawClass == Change::class.java) {
            chain.next().resolve(
                unwrapped(type, javaType.containedType(0).rawClass),
                context,
                chain,
            )
        } else {
            chain.next().resolve(type, context, chain).also { schema ->
                val changes =
                    ModelProperties.of(
                        javaType.rawClass,
                    ) { it.jvmErasure == Change::class }
                if (changes.isNotEmpty()) {
                    ModelProperties
                        .modelOf(
                            schema,
                            context,
                        )?.let { optional(it, changes) }
                }
            }
        }
    }

    private fun unwrapped(
        type: AnnotatedType,
        inner: Class<*>,
    ): AnnotatedType =
        AnnotatedType()
            .type(inner)
            .ctxAnnotations(type.ctxAnnotations)
            .jsonViewAnnotation(type.jsonViewAnnotation)
            .parent(type.parent)
            .propertyName(type.propertyName)
            .schemaProperty(type.isSchemaProperty)
            .resolveAsRef(type.isResolveAsRef)

    private fun optional(
        model: Schema<*>,
        changes: List<KProperty1<out Any, *>>,
    ) {
        changes.forEach { change ->
            model.required?.remove(change.name)
            if (change.returnType.arguments
                    .single()
                    .type
                    ?.isMarkedNullable == true
            ) {
                model.properties?.computeIfPresent(
                    change.name,
                ) { _, property -> nullable(property) }
            }
        }
        if (model.required?.isEmpty() == true) model.required = null
    }

    private fun nullable(property: Schema<*>): Schema<*> =
        Schema<Any>().oneOf(listOf(property, Schema<Any>().also { it.types = setOf("null") }))
}
