package com.lumeserve.api.identity

import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.util.UUID

@JvmInline
value class MagicLinkId(
    val value: UUID,
) {
    override fun toString() = "magic-link:$value"

    companion object {
        fun new(clock: Clock) = MagicLinkId(UuidV7.next(clock))
    }
}
