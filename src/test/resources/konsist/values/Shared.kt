package com.lumeserve.api.shared

import java.util.UUID

data class AccountId(
    val value: UUID,
)

class Email(
    val value: String,
)

@JvmInline
value class PersonId(
    val value: UUID,
)

enum class Language(
    val code: String,
) {
    PT,
    EN,
}
