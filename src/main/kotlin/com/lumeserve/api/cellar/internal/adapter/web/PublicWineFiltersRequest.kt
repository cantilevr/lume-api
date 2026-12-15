package com.lumeserve.api.cellar.internal.adapter.web

/** A seller's catalogue's filters: no status, since it holds only published wines. */
data class PublicWineFiltersRequest(
    val producer: String? = null,
    val region: String? = null,
    val grape: String? = null,
) {
    /** Each trimmed, as stored values are, and none when blank. */
    fun trimmed() = PublicWineFiltersRequest(producer.trimmed(), region.trimmed(), grape.trimmed())

    private fun String?.trimmed(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
