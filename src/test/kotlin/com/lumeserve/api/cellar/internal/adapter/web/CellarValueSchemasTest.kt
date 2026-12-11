package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Grape
import com.lumeserve.api.cellar.internal.core.domain.Grapes
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.platform.testing.TextValueType
import com.lumeserve.api.platform.testing.refusalOf
import com.lumeserve.api.platform.web.ValueRules
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Year

class CellarValueSchemasTest {
    @Test
    fun `a grape refuses with the codes its schema's rules name`() {
        // given
        val grape = TextValueType(CellarValueSchemas().grapeSchema(), Grape::of)

        // when, then
        grape.refusesWithItsSchemasCodes()
    }

    @Test
    fun `the text schemas hold the domain's limits, refused with their own codes`() {
        // given
        val cellar = CellarValueSchemas()

        // when, then
        listOf(
            Triple(cellar.producerSchema(), Producer.MAX) { raw: String -> Producer.of(raw) },
            Triple(cellar.regionSchema(), Region.MAX) { raw: String -> Region.of(raw) },
            Triple(cellar.grapeSchema(), Grape.MAX) { raw: String -> Grape.of(raw) },
        ).forEach { (schema, max, of) ->
            schema.maxLength shouldBe max
            refusalOf { checkNotNull(of("a".repeat(max + 1))) } shouldBe
                schema.codeOf(ValueRules.TOO_LONG)
        }
    }

    @Test
    fun `grapes refuse one too many with the code their schema's maxItems names`() {
        // given
        val schema = CellarValueSchemas().grapesSchema()
        val grapes = (0..schema.maxItems).map { Grape.of("Grape $it") }

        // when, then
        schema.maxItems shouldBe Grapes.MAX
        refusalOf { Grapes.of(grapes) } shouldBe schema.codeOf(ValueRules.TOO_MANY)
    }

    @Test
    fun `the number schemas name in x-codes the codes their rules refuse with`() {
        // given
        val cellar = CellarValueSchemas()
        val vintage = cellar.vintageSchema()
        val alcohol = cellar.alcoholSchema()
        val today = Year.of(2026)

        // when, then
        vintage.maximum shouldBe null
        vintage.codes.keys shouldBe setOf(ValueRules.TOO_SMALL)
        alcohol.codes.keys shouldBe setOf(ValueRules.TOO_SMALL, ValueRules.TOO_LARGE)
        refusalOf { Vintage.of(checkNotNull(vintage.minimum).toInt() - 1, today) } shouldBe
            vintage.codeOf(ValueRules.TOO_SMALL)
        refusalOf { Alcohol.of(checkNotNull(alcohol.minimum).toInt() - 1) } shouldBe
            alcohol.codeOf(ValueRules.TOO_SMALL)
        refusalOf { Alcohol.of(checkNotNull(alcohol.maximum).toInt() + 1) } shouldBe
            alcohol.codeOf(ValueRules.TOO_LARGE)
    }
}
