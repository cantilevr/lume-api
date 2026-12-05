package com.lumeserve.api.platform.web

import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import io.swagger.v3.oas.models.media.IntegerSchema
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.media.StringSchema
import org.springdoc.core.customizers.GlobalOpenApiCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ValueSchemas {
    @Bean
    fun emailSchema(): ValueSchema = ValueSchema("email", maxLength = Email.MAX, format = "email")

    @Bean
    fun languageSchema(): ValueSchema =
        ValueSchema(
            "language",
            values =
                Language.entries.map {
                    it.key
                },
        )

    @Bean
    fun writeValueSchemas(schemas: List<ValueSchema>): GlobalOpenApiCustomizer =
        GlobalOpenApiCustomizer { openApi ->
            schemas.sortedBy { it.name }.forEach {
                openApi.components.addSchemas(
                    it.name,
                    specOf(it),
                )
            }
        }

    private fun specOf(schema: ValueSchema): Schema<*> {
        val spec = if (schema.isNumber) numberSpecOf(schema) else textSpecOf(schema)
        if (schema.codes.isNotEmpty()) spec.addExtension(CODES, schema.codes.toSortedMap())
        return spec
    }

    private fun textSpecOf(schema: ValueSchema): StringSchema {
        val spec = StringSchema()
        schema.minLength?.let { spec.minLength(it) }
        schema.maxLength?.let { spec.maxLength(it) }
        schema.format?.let { spec.format(it) }
        schema.pattern?.let { spec.pattern(it) }
        schema.values?.let { spec._enum(it) }
        return spec
    }

    private fun numberSpecOf(schema: ValueSchema): IntegerSchema {
        val spec = IntegerSchema()
        spec.format("int64")
        spec.maximum(schema.maximum?.toBigDecimal())
        return spec
    }

    private companion object {
        const val CODES = "x-codes"
    }
}
