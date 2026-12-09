package com.lumeserve.api.platform.web

import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.media.Schema
import kotlin.reflect.KProperty1
import kotlin.reflect.KType
import kotlin.reflect.full.memberProperties

internal object ModelProperties {
    fun of(
        type: Class<*>,
        matching: (KType) -> Boolean,
    ): List<KProperty1<out Any, *>> =
        if (type.isPrimitive || type.isArray || type.packageName.startsWith("java.")) {
            emptyList()
        } else {
            runCatching { type.kotlin.memberProperties }
                .getOrDefault(emptyList())
                .filter { matching(it.returnType) }
        }

    fun modelOf(
        schema: Schema<*>?,
        context: ModelConverterContext,
    ): Schema<*>? {
        val ref = schema?.`$ref` ?: return schema
        return context.definedModels[ref.removePrefix(Components.COMPONENTS_SCHEMAS_REF)]
    }
}
