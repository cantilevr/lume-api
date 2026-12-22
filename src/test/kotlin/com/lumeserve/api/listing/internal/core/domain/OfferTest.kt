package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.util.UUID

class OfferTest {
    private val id = OfferId(UUID.randomUUID())
    private val bottle = Quantity.of(750, QuantityUnit.ML)

    @Nested
    inner class Of {
        @Test
        fun `keeps one unit at a price above zero`() {
            // when
            val offer = Offer.of(id, bottle, 1, Money.euros(1))

            // then
            offer.units shouldBe 1
            offer.price shouldBe Money.euros(1)
        }

        @Test
        fun `refuses units under 1`() {
            // when
            val zero =
                shouldThrow<InvalidValue> { Offer.of(id, bottle, 0, Money.euros(1250)) }

            // then
            zero.code shouldBe "listing.offer.units_invalid"
        }

        @Test
        fun `refuses a price of zero or less`() {
            // when
            val free = shouldThrow<InvalidValue> { Offer.of(id, bottle, 1, Money.euros(0)) }
            val negative =
                shouldThrow<InvalidValue> { Offer.of(id, bottle, 1, Money.euros(-1)) }

            // then
            free.code shouldBe "listing.offer.price_invalid"
            negative.code shouldBe "listing.offer.price_invalid"
        }

        @Test
        fun `refuses units first when both are wrong`() {
            // when
            val both = shouldThrow<InvalidValue> { Offer.of(id, bottle, 0, Money.euros(0)) }

            // then
            both.code shouldBe "listing.offer.units_invalid"
        }
    }

    @Nested
    inner class IsLike {
        @Test
        fun `is like another of the same quantity and units, whatever their price`() {
            // given
            val offer = Offer.of(id, bottle, 6, Money.euros(6000))

            // when
            val like = offer.isLike(Offer.of(OfferId(UUID.randomUUID()), bottle, 6, Money.euros(1)))

            // then
            like shouldBe true
        }

        @Test
        fun `is unlike another of another quantity or other units`() {
            // given
            val offer = Offer.of(id, bottle, 1, Money.euros(1250))
            val magnum = Offer.of(id, Quantity.of(1500, QuantityUnit.ML), 1, Money.euros(1250))
            val case = Offer.of(id, bottle, 6, Money.euros(1250))

            // when
            val likeMagnum = offer.isLike(magnum)
            val likeCase = offer.isLike(case)

            // then
            likeMagnum shouldBe false
            likeCase shouldBe false
        }
    }
}
