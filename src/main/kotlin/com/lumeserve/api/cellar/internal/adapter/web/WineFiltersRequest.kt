package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.application.port.WineQuery
import com.lumeserve.api.cellar.internal.core.domain.WineStatus

data class WineFiltersRequest(
    val status: WineStatus? = null,
    val producer: String? = null,
    val region: String? = null,
    val grape: String? = null,
) {
    fun query() = WineQuery(status, producer.trimmed(), region.trimmed(), grape.trimmed())
}

/** A filter trimmed, and none when blank. */
internal fun String?.trimmed(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
