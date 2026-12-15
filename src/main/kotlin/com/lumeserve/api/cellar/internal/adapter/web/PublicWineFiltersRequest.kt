package com.lumeserve.api.cellar.internal.adapter.web

/** A seller's catalogue's filters: no status, since it holds only published wines. */
data class PublicWineFiltersRequest(
    val producer: String? = null,
    val region: String? = null,
    val grape: String? = null,
)
