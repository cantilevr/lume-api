package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.testing.fixtures.module.ChangeWidgetRequest
import com.lumeserve.api.platform.testing.fixtures.module.WidgetRequest
import com.lumeserve.api.platform.testing.fixtures.module.WidgetSchemas
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverters
import io.swagger.v3.oas.models.media.Schema
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class TranslatedTextSchemasTest {
    private val name = "#/components/schemas/${WidgetSchemas.NAME}"

    @Nested
    inner class ARequest {
        @Test
        fun `a translated text is a map whose values refer to its value schema`() {
            // given
            val request = WidgetRequest::class.java

            // when
            val field = modelOf(request).properties.getValue("name")

            // then
            field.types shouldBe setOf("object")
            valuesOf(field) shouldBe name
        }

        @Test
        fun `a translated text that may be left out is a map too`() {
            // given
            val request = WidgetRequest::class.java

            // when
            val field = modelOf(request).properties.getValue("nickname")

            // then
            field.types shouldContain "object"
            valuesOf(field) shouldBe name
        }

        @Test
        fun `a field that isn't a map keeps its reference`() {
            // given
            val request = WidgetRequest::class.java

            // when
            val field = modelOf(request).properties.getValue("size")

            // then
            field.`$ref` shouldBe "#/components/schemas/${WidgetSchemas.SIZE}"
        }
    }

    @Nested
    inner class AChange {
        @Test
        fun `a change of a translated text is a map whose values refer to its value schema`() {
            // given
            val request = ChangeWidgetRequest::class.java

            // when
            val field = modelOf(request).properties.getValue("name")

            // then
            field.types shouldBe setOf("object")
            valuesOf(field) shouldBe name
        }

        @Test
        fun `a change that can clear a translated text is a map or null`() {
            // given
            val request = ChangeWidgetRequest::class.java

            // when
            val field = modelOf(request).properties.getValue("nickname")

            // then
            field.oneOf.map { it.types } shouldContainExactly listOf(setOf("object"), setOf("null"))
            valuesOf(field.oneOf.first()) shouldBe name
        }

        @Test
        fun `either converter may run first`() {
            // given
            val type = ChangeWidgetRequest::class.java

            // when
            val reversed = modelOf(type, TranslatedTextSchemas(), ChangeSchemas())

            // then
            reversed shouldBe modelOf(type)
        }
    }

    private fun modelOf(
        type: Class<*>,
        vararg converters: ModelConverter = arrayOf(ChangeSchemas(), TranslatedTextSchemas()),
    ): Schema<*> =
        checkNotNull(
            ModelConverters(true)
                .apply { converters.forEach(::addConverter) }
                .readAll(AnnotatedType(type))[type.simpleName],
        )

    private fun valuesOf(map: Schema<*>): String? = (map.additionalProperties as Schema<*>).`$ref`
}
