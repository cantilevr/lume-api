package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.shared.Currency
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import io.swagger.v3.oas.models.media.ArraySchema
import io.swagger.v3.oas.models.media.IntegerSchema
import io.swagger.v3.oas.models.media.ObjectSchema
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.media.StringSchema
import org.springdoc.core.customizers.GlobalOpenApiCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ValueSchemas {
    @Bean
    fun emailSchema(): ValueSchema.Text =
        ValueSchema.Text("email", maxLength = Email.MAX, format = "email")

    @Bean
    fun languageSchema(): ValueSchema.Text =
        ValueSchema.Text(LANGUAGE, values = Language.entries.map { it.key })

    @Bean
    fun languagesSchema(): ValueSchema.ListOf =
        ValueSchema.ListOf(
            "languages",
            items = LANGUAGE,
            minItems = 1,
            maxItems = Language.entries.size,
            unique = true,
        )

    @Bean
    fun moneySchema(): ValueSchema.Fields = moneyOf("money")

    @Bean
    fun writeValueSchemas(schemas: List<ValueSchema>): GlobalOpenApiCustomizer =
        GlobalOpenApiCustomizer { openApi ->
            schemas.flatMap(::withFields).sortedBy { it.name }.forEach {
                openApi.components.addSchemas(
                    it.name,
                    specOf(it),
                )
            }
        }

    @Bean
    fun writeListsAsRefs(): GlobalOpenApiCustomizer =
        GlobalOpenApiCustomizer { openApi -> writeListsAsRefs(openApi.components.schemas.values) }

    private fun specOf(schema: ValueSchema): Schema<*> {
        val spec =
            when (schema) {
                is ValueSchema.Text -> textSpecOf(schema)
                is ValueSchema.Number -> numberSpecOf(schema)
                is ValueSchema.ListOf -> listSpecOf(schema)
                is ValueSchema.Fields -> fieldsSpecOf(schema)
            }
        if (schema.codes.isNotEmpty()) spec.addExtension(CODES, schema.codes.toSortedMap())
        return spec
    }

    private fun withFields(schema: ValueSchema): List<ValueSchema> =
        when (schema) {
            is ValueSchema.Fields -> listOf(schema) + schema.fields.values.flatMap(::withFields)
            is ValueSchema.Text, is ValueSchema.Number, is ValueSchema.ListOf -> listOf(schema)
        }

    private fun textSpecOf(schema: ValueSchema.Text): StringSchema {
        val spec = StringSchema()
        schema.minLength?.let { spec.minLength(it) }
        schema.maxLength?.let { spec.maxLength(it) }
        schema.format?.let { spec.format(it) }
        schema.pattern?.let { spec.pattern(it) }
        schema.values?.let { spec._enum(it) }
        return spec
    }

    private fun numberSpecOf(schema: ValueSchema.Number): IntegerSchema {
        val spec = IntegerSchema()
        spec.format("int64")
        schema.minimum?.let { spec.minimum(it.toBigDecimal()) }
        schema.maximum?.let { spec.maximum(it.toBigDecimal()) }
        return spec
    }

    private fun listSpecOf(schema: ValueSchema.ListOf): ArraySchema {
        val spec = ArraySchema()
        spec.items(Schema<Any>().`$ref`("#/components/schemas/${schema.items}"))
        schema.minItems?.let { spec.minItems(it) }
        spec.maxItems(schema.maxItems)
        if (schema.unique) spec.uniqueItems(true)
        return spec
    }

    private fun fieldsSpecOf(schema: ValueSchema.Fields): ObjectSchema {
        val spec = ObjectSchema()
        schema.fields.forEach { (field, value) ->
            spec.addProperty(field, Schema<Any>().`$ref`("#/components/schemas/${value.name}"))
        }
        spec.required(schema.fields.keys.toList())
        return spec
    }

    companion object {
        private const val CODES = "x-codes"
        private const val LANGUAGE = "language"
        private const val MALFORMED = PlatformErrors.REQUEST_FIELD_MALFORMED

        fun writeListsAsRefs(models: Collection<Schema<*>>) {
            models
                .flatMap { it.properties?.values.orEmpty() }
                .filter { it.`$ref` != null && it.items != null }
                .forEach {
                    it.items = null
                    it.types = null
                    it.type = null
                }
        }

        fun moneyOf(
            name: String,
            minimumCents: Long? = null,
            codes: Map<String, String> = emptyMap(),
        ): ValueSchema.Fields =
            ValueSchema.Fields(
                name,
                fields =
                    mapOf(
                        "cents" to
                            ValueSchema.Number(
                                "$name.cents",
                                minimumCents,
                                codes = mapOf(ValueRules.REQUIRED to MALFORMED) + codes,
                            ),
                        "currency" to
                            ValueSchema.Text(
                                "$name.currency",
                                values = Currency.entries.map { it.name },
                                codes =
                                    mapOf(
                                        ValueRules.REQUIRED to MALFORMED,
                                        ValueRules.INVALID to MALFORMED,
                                    ),
                            ),
                    ),
            )
    }
}
