package com.lumeserve.api.platform.event

import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.util.UUID

@JvmInline
value class EventId(
    val value: UUID,
) {
    override fun toString() = "event:$value"

    companion object {
        fun new(clock: Clock) = EventId(UuidV7.next(clock))
    }
}
