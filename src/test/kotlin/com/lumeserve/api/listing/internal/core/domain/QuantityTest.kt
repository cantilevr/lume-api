package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import com.lumeserve.api.listing.Quantity as FrontQuantity
import com.lumeserve.api.listing.QuantityUnit as FrontUnit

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

    @Nested
    inner class TheFrontDoorsCopy {
        @ParameterizedTest
        @ValueSource(ints = [-750, 0, 1, 750])
        fun `refuses and keeps the same quantities as the domain's`(amount: Int) {
            // when
            val domain = runCatching { Quantity.of(amount, QuantityUnit.ML) }
            val front = runCatching { FrontQuantity.of(amount, FrontUnit.ML) }

            // then
            front.getOrNull()?.amount shouldBe domain.getOrNull()?.amount
            (front.exceptionOrNull() as? InvalidValue)?.code shouldBe
                (domain.exceptionOrNull() as? InvalidValue)?.code
        }

        @Test
        fun `has the same units as the domain's`() {
            // then
            FrontUnit.entries.map { it.name } shouldBe QuantityUnit.entries.map { it.name }
        }
    }
}
