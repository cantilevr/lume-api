package com.lumeserve.api.cellar.internal.adapter.web

import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema

data class PublicWineFiltersRequest(
    val producer: String? = null,
    val region: String? = null,
    val grape: String? = null,
    @field:ArraySchema(
        schema = Schema(type = "string", format = "uuid"),
        maxItems = SellerController.MAX_IDS,
    )
    val ids: List<String>? = null,
) {
    fun trimmed() =
        PublicWineFiltersRequest(producer.trimmed(), region.trimmed(), grape.trimmed(), ids)

    private fun String?.trimmed(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
