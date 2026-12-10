package com.lumeserve.api.cellar.internal.core.application.port

import com.lumeserve.api.cellar.internal.core.domain.WineStatus

data class WineQuery(
    val status: WineStatus? = null,
)
