package com.lumeserve.api.platform.command

import java.util.UUID

@JvmInline
value class CommandId(
    val value: UUID,
) {
    override fun toString() = "command:$value"
}
