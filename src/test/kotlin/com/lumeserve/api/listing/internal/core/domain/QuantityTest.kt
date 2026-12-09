package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class QuantityTest {
    @Nested
    inner class Of {
        @Test
        fun `keeps an amount above zero, with its unit`() {
            // when
            val quantity = Quantity.of(1, QuantityUnit.G)

            // then
            quantity.amount shouldBe 1
            quantity.unit shouldBe QuantityUnit.G
        }

        @Test
        fun `refuses zero or less`() {
            // when
            val zero = shouldThrow<InvalidValue> { Quantity.of(0, QuantityUnit.ML) }
            val negative = shouldThrow<InvalidValue> { Quantity.of(-750, QuantityUnit.ML) }

            // then
            zero.code shouldBe "listing.quantity.invalid"
            negative.code shouldBe "listing.quantity.invalid"
        }
    }
}
