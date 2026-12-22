package com.lumeserve.api.cellar.internal.core.application.port

import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.shared.ListingId

data class WineQuery(
    val status: WineStatus? = null,
    val producer: String? = null,
    val region: String? = null,
    val grape: String? = null,
    val ids: Set<ListingId>? = null,
)
