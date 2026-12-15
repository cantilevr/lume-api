package com.lumeserve.api.cellar.internal.core.application.view

import com.lumeserve.api.cellar.internal.core.application.port.WineFilters
import com.lumeserve.api.cellar.internal.core.application.service.Seller
import com.lumeserve.api.shared.Languages

data class SellerView(
    val name: String,
    val logoUrl: String?,
    val whatsapp: String?,
    val languages: Languages,
    val filters: WineFilters,
) {
    companion object {
        fun from(
            seller: Seller,
            filters: WineFilters,
        ): SellerView =
            SellerView(
                seller.details.name,
                seller.details.logoUrl,
                seller.details.whatsapp,
                seller.details.languages,
                filters,
            )
    }
}
