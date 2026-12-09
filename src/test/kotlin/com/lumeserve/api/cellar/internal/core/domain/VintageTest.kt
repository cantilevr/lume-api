package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Year

class VintageTest {
    private val today = Year.of(2026)

    @Nested
    inner class Of {
        @Test
        fun `takes 1800 to this year`() {
            Vintage.of(1800, today).year shouldBe 1800
            Vintage.of(2026, today).year shouldBe 2026
        }

        @Test
        fun `refuses a year before 1800`() {
            // when
            val early = shouldThrow<InvalidValue> { Vintage.of(1799, today) }

            // then
            early.code shouldBe "cellar.vintage.invalid"
            early.params shouldBe mapOf("min" to 1800, "max" to 2026)
        }

        @Test
        fun `refuses a year after this one`() {
            // when
            val typo = shouldThrow<InvalidValue> { Vintage.of(2207, today) }
            val nextYear = shouldThrow<InvalidValue> { Vintage.of(2027, today) }

            // then
            typo.code shouldBe "cellar.vintage.invalid"
            nextYear.code shouldBe "cellar.vintage.invalid"
        }
    }

    @Nested
    inner class Stored {
        @Test
        fun `rebuilds a stored year without checking it against today`() {
            Vintage.stored(2026).year shouldBe 2026
        }
    }
}
