package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class AlcoholTest {
    @Nested
    inner class Of {
        @Test
        fun `takes 0 to 250 tenths`() {
            Alcohol.of(0).tenths shouldBe 0
            Alcohol.of(135).tenths shouldBe 135
            Alcohol.of(250).tenths shouldBe 250
        }

        @Test
        fun `refuses below 0 and above 250`() {
            // when
            val below = shouldThrow<InvalidValue> { Alcohol.of(-1) }
            val above = shouldThrow<InvalidValue> { Alcohol.of(251) }

            // then
            below.code shouldBe "cellar.alcohol.invalid"
            above.code shouldBe "cellar.alcohol.invalid"
            above.params shouldBe mapOf("min" to 0, "max" to 250)
        }
    }
}
