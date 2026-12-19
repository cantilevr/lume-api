package com.lumeserve.api.platform.security

import java.util.UUID

@JvmInline
value class ConnectionId(
    val value: UUID,
) {
    override fun toString() = "connection:$value"
}
