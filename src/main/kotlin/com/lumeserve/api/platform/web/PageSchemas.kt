package com.lumeserve.api.platform.web

import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.core.util.Json
import io.swagger.v3.oas.models.media.Schema
import org.springframework.stereotype.Component

@Component
class PageSchemas : ModelConverter {
    override fun resolve(
        type: AnnotatedType?,
        context: ModelConverterContext?,
        chain: Iterator<ModelConverter>,
    ): Schema<*>? {
        if (type?.type == null || !chain.hasNext()) return null
        val javaType = Json.mapper().constructType(type.type)
        val named =
            if (javaType.rawClass == PageResponse::class.java && type.name == null) {
                type.name("${javaType.containedType(0).rawClass.simpleName}Page")
            } else {
                type
            }
        return chain.next().resolve(named, context, chain)
    }
}
