package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.testing.fixtures.module.WidgetSchemas
import io.kotest.matchers.shouldBe
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.media.Schema
import org.junit.jupiter.api.Test

class ValueSchemasTest {
    @Test
    fun `a number is written with its minimum and maximum`() {
        // when
        val size = specOf(WidgetSchemas.SIZE)

        // then
        size.types shouldBe setOf("integer")
        size.format shouldBe "int64"
        size.minimum shouldBe 1.toBigDecimal()
        size.maximum shouldBe 99.toBigDecimal()
    }

    @Test
    fun `a number below its minimum is coded too_small`() {
        // when
        val size = specOf(WidgetSchemas.SIZE)

        // then
        WidgetSchemas.size.codeOf(ValueRules.TOO_SMALL) shouldBe "${WidgetSchemas.SIZE}.too_small"
        size.extensions shouldBe null
    }

    @Test
    fun `a number naming its own too_small code writes it in x-codes`() {
        // when
        val parts = specOf(WidgetSchemas.PARTS)

        // then
        parts.minimum shouldBe 2.toBigDecimal()
        WidgetSchemas.parts.codeOf(ValueRules.TOO_SMALL) shouldBe WidgetSchemas.PARTS_TOO_FEW
        parts.extensions shouldBe
            mapOf("x-codes" to mapOf(ValueRules.TOO_SMALL to WidgetSchemas.PARTS_TOO_FEW))
    }

    private fun specOf(name: String): Schema<*> =
        OpenAPI()
            .components(Components())
            .also {
                ValueSchemas()
                    .writeValueSchemas(listOf(WidgetSchemas.size, WidgetSchemas.parts))
                    .customise(it)
            }.components.schemas
            .getValue(name)
}
