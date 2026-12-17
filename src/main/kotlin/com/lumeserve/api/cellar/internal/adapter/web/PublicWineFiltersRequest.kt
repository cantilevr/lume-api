package com.lumeserve.api.cellar.internal.adapter.web

data class PublicWineFiltersRequest(
    val producer: String? = null,
    val region: String? = null,
    val grape: String? = null,
) {
    fun trimmed() = PublicWineFiltersRequest(producer.trimmed(), region.trimmed(), grape.trimmed())

    private fun String?.trimmed(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
