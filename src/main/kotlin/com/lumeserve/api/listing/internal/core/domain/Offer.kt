package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId

@ConsistentCopyVisibility
data class Offer private constructor(
    val id: OfferId,
    val quantity: Quantity?,
    val units: Int,
    val price: Money,
) {
    fun isLike(other: Offer): Boolean = quantity == other.quantity && units == other.units

    companion object {
        fun of(
            id: OfferId,
            quantity: Quantity?,
            units: Int,
            price: Money,
        ): Offer {
            if (units < 1) refuse(ListingErrors.OFFER_UNITS_INVALID, "units")
            if (price.cents <= 0) refuse(ListingErrors.OFFER_PRICE_INVALID, "price")
            return Offer(id, quantity, units, price)
        }

        private fun refuse(
            code: String,
            at: String,
        ): Nothing = throw InvalidValue(code, at = at)
    }
}
