package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.util.UUID

@JvmInline
value class CommandId(
    val value: UUID,
) {
    override fun toString() = "command:$value"

    companion object {
        fun new(clock: Clock) = CommandId(UuidV7.next(clock))
    }
}
