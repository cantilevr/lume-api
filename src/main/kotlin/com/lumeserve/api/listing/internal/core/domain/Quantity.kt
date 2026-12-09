package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.shared.InvalidValue

enum class QuantityUnit {
    ML,
    G,
}

@ConsistentCopyVisibility
data class Quantity private constructor(
    val amount: Int,
    val unit: QuantityUnit,
) {
    companion object {
        fun of(
            amount: Int,
            unit: QuantityUnit,
        ): Quantity {
            if (amount <= 0) throw InvalidValue(ListingErrors.QUANTITY_INVALID)
            return Quantity(amount, unit)
        }
    }
}
