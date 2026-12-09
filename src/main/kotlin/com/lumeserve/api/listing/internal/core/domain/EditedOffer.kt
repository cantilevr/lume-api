package com.lumeserve.api.listing.internal.core.domain

sealed interface EditedOffer {
    val offer: Offer

    @JvmInline
    value class Kept(
        override val offer: Offer,
    ) : EditedOffer

    @JvmInline
    value class Added(
        override val offer: Offer,
    ) : EditedOffer
}
