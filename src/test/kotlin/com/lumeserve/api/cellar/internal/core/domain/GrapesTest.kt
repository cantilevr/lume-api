package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class GrapesTest {
    @Nested
    inner class Of {
        @Test
        fun `keeps the grapes in the seller's order`() {
            // given
            val grapes = grapes("Touriga Nacional", "Baga", "Alvarinho")

            // when
            val kept = Grapes.of(grapes)

            // then
            kept.values shouldBe grapes
        }

        @Test
        fun `takes 10 grapes and refuses 11`() {
            // when
            val ten = Grapes.of(grapes(*Array(10) { "Grape $it" }))
            val eleven = shouldThrow<InvalidValue> { Grapes.of(grapes(*Array(11) { "Grape $it" })) }

            // then
            ten.values.size shouldBe 10
            eleven.code shouldBe "cellar.grapes.too_many"
            eleven.params shouldBe mapOf("max" to 10)
        }

        @Test
        fun `refuses two grapes that differ only in case or accents`() {
            // when
            val case =
                shouldThrow<InvalidValue> {
                    Grapes.of(
                        grapes("Touriga Nacional", "touriga nacional"),
                    )
                }
            val accents = shouldThrow<InvalidValue> { Grapes.of(grapes("Castelão", "Castelao")) }

            // then
            case.code shouldBe "cellar.grapes.duplicate"
            accents.code shouldBe "cellar.grapes.duplicate"
        }

        @Test
        fun `refuses too many before a duplicate`() {
            // when
            val both = shouldThrow<InvalidValue> { Grapes.of(grapes(*Array(11) { "Baga" })) }

            // then
            both.code shouldBe "cellar.grapes.too_many"
        }

        @Test
        fun `takes none`() {
            Grapes.of(emptyList()) shouldBe Grapes.NONE
        }
    }

    private fun grapes(vararg names: String) = names.map(Grape::of)
}
