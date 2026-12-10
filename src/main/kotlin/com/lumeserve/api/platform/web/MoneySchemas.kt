package com.lumeserve.api.platform.web

import com.lumeserve.api.shared.Money
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.core.util.Json
import io.swagger.v3.oas.models.media.Schema
import org.springframework.stereotype.Component

@Component
class MoneySchemas : ModelConverter {
    override fun resolve(
        type: AnnotatedType?,
        context: ModelConverterContext?,
        chain: Iterator<ModelConverter>,
    ): Schema<*>? =
        when {
            isMoney(type) -> Schema<Any>().`$ref`(MONEY)
            chain.hasNext() -> chain.next().resolve(type, context, chain)
            else -> null
        }

    private fun isMoney(type: AnnotatedType?): Boolean =
        type?.type?.let { Json.mapper().constructType(it).rawClass == Money::class.java } == true

    private companion object {
        const val MONEY = "#/components/schemas/money"
    }
}
