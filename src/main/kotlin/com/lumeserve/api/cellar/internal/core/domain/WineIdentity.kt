package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.shared.folded

@ConsistentCopyVisibility
data class WineIdentity private constructor(
    val producer: String,
    val vintage: Int?,
    val names: Set<String>,
) {
    fun sameAs(other: WineIdentity): Boolean =
        producer == other.producer &&
            vintage == other.vintage &&
            names.any { it in other.names }

    companion object {
        fun of(
            facts: WineFacts,
            names: Collection<String>,
        ): WineIdentity? {
            val producer = facts.producer ?: return null
            if (names.isEmpty()) return null
            return WineIdentity(
                producer.value.folded(),
                facts.vintage?.year,
                names.map { it.folded() }.toSet(),
            )
        }
    }
}
