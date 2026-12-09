package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.listing.Quantity
import com.lumeserve.api.listing.QuantityUnit
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class WineOffersTest {
    @Nested
    inner class Check {
        @Test
        fun `passes offers in millilitres`() {
            shouldNotThrowAny {
                WineOffers.check(
                    listOf(
                        WineOffer(Quantity.of(750, QuantityUnit.ML), 1),
                        WineOffer(Quantity.of(750, QuantityUnit.ML), 6),
                        WineOffer(Quantity.of(150, QuantityUnit.ML), 1),
                    ),
                )
            }
        }

        @Test
        fun `fails as a bug on an offer with no quantity or one in grams`() {
            shouldThrow<IllegalStateException> { WineOffers.check(listOf(WineOffer(null, 1))) }
            shouldThrow<IllegalStateException> {
                WineOffers.check(listOf(WineOffer(Quantity.of(500, QuantityUnit.G), 1)))
            }
        }
    }
}
