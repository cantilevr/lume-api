package com.lumeserve.api.shared

import java.util.UUID

@JvmInline
value class AccountId(
    val value: UUID,
) {
    override fun toString() = "account:$value"
}

@JvmInline
value class MagicLinkId(
    val value: UUID,
) {
    override fun toString(): String = "magic-link:$value"
}

@JvmInline
value class PersonId(
    val value: UUID,
)

@JvmInline
value class SessionId(
    val value: UUID,
) {
    override fun toString() = "SessionId($value)"
}

@JvmInline
value class CommandId(
    val value: UUID,
) {
    override fun toString() = "cmd:$value"
}
