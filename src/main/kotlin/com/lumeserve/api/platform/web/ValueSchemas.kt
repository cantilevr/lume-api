package com.lumeserve.api.platform.web

import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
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

    private fun specOf(schema: ValueSchema): StringSchema {
        val spec = StringSchema()
        schema.minLength?.let { spec.minLength(it) }
        schema.maxLength?.let { spec.maxLength(it) }
        schema.format?.let { spec.format(it) }
        schema.pattern?.let { spec.pattern(it) }
        schema.values?.let { spec._enum(it) }
        return spec
    }
}
