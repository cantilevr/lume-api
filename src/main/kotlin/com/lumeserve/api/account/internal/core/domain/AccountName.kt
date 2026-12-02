package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.ValueSchema

@JvmInline
value class AccountName private constructor(
    val value: String,
) {
    companion object {
        const val MAX = 80

        val schema = ValueSchema("account.name", minLength = 1, maxLength = MAX)

        fun of(raw: String?): AccountName {
            val value = raw.orEmpty().trim()
            when {
                value.isEmpty() -> throw InvalidValue(AccountErrors.NAME_REQUIRED)

                value.length > MAX -> throw InvalidValue(
                    AccountErrors.NAME_TOO_LONG,
                    mapOf("max" to MAX),
                )
            }
            return AccountName(value)
        }
    }
}
