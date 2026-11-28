package com.lumeserve.api.platform.security

import java.util.UUID

@JvmInline
value class SessionId(
    val value: UUID,
) {
    override fun toString() = "session:$value"
}
