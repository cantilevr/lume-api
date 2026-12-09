package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
import com.lumeserve.api.shared.folded

@ConsistentCopyVisibility
data class Offer private constructor(
    val id: OfferId,
    val label: TranslatedText?,
    val quantity: Quantity?,
    val units: Int,
    val price: Money,
) {
    fun isLike(other: Offer): Boolean =
        quantity == other.quantity && units == other.units && sameLabel(other)

    private fun sameLabel(other: Offer): Boolean =
        label?.values?.mapValues { it.value.folded() } ==
            other.label?.values?.mapValues { it.value.folded() }

    companion object {
        const val LABEL_MAX = 80

        fun of(
            id: OfferId,
            label: TranslatedText?,
            quantity: Quantity?,
            units: Int,
            price: Money,
        ): Offer {
            if (units < 1) refuse(ListingErrors.OFFER_UNITS_INVALID, "units")
            if (price.cents <= 0) refuse(ListingErrors.OFFER_PRICE_INVALID, "price")
            return Offer(id, label, quantity, units, price)
        }

        private fun refuse(
            code: String,
            at: String,
        ): Nothing = throw InvalidValue(code, at = at)
    }
}
