package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.application.port.WineFilters
import com.lumeserve.api.cellar.internal.core.application.view.SellerView
import io.swagger.v3.oas.annotations.media.Schema

data class SellerResponse(
    val name: String,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val logoUrl: String?,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val whatsapp: String?,
    @field:Schema(ref = "#/components/schemas/languages")
    val languages: List<String>,
    val filters: FiltersResponse,
) {
    companion object {
        fun of(view: SellerView) =
            SellerResponse(
                view.name,
                view.logoUrl,
                view.whatsapp,
                view.languages.values.map { it.key },
                FiltersResponse.of(view.filters),
            )
    }
}

data class FiltersResponse(
    val producers: List<String>,
    val regions: List<String>,
    val grapes: List<String>,
) {
    companion object {
        fun of(filters: WineFilters) =
            FiltersResponse(filters.producers, filters.regions, filters.grapes)
    }
}
