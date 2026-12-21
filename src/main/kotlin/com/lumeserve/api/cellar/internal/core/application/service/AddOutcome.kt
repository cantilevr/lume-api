package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.platform.error.Refusal

sealed interface AddOutcome {
    val index: Int
}

data class Added(
    override val index: Int,
    val record: WineRecord,
) : AddOutcome

data class NotAdded(
    override val index: Int,
    val refusal: Refusal,
) : AddOutcome
