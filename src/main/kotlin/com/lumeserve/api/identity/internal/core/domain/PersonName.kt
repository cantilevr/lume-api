package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.shared.InvalidValue

@JvmInline
value class PersonName private constructor(
    val value: String,
) {
    override fun toString() = "PersonName(***)"

    companion object {
        const val MAX = 80

        fun of(raw: String?): PersonName {
            val value = raw.orEmpty().trim()
            when {
                value.isEmpty() -> throw InvalidValue(IdentityErrors.NAME_REQUIRED)

                value.length > MAX -> throw InvalidValue(
                    IdentityErrors.NAME_TOO_LONG,
                    mapOf("max" to MAX),
                )
            }
            return PersonName(value)
        }
    }
}
