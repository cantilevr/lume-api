package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Module
import java.util.Locale

@JvmInline
value class PublicAddress private constructor(
    val value: String,
) {
    companion object {
        const val MIN = 3
        const val MAX = 40
        const val SPEC_PATTERN =
            """^ *(?=[A-Za-z0-9-]{$MIN,$MAX} *$)[A-Za-z0-9]+(-[A-Za-z0-9]+)* *$"""

        val RESERVED: Set<String> =
            Module.entries.map { it.key }.toSet() +
                setOf(
                    "www",
                    "api",
                    "admin",
                    "app",
                    "console",
                    "files",
                    "help",
                    "status",
                    "mail",
                    "static",
                    "assets",
                    "health",
                    "fail",
                )

        private val ADDRESS = Regex("""[a-z0-9]+(-[a-z0-9]+)*""")

        fun of(raw: String?): PublicAddress {
            val value = raw.orEmpty().trim().lowercase(Locale.ROOT)
            if (value.length !in MIN..MAX || !ADDRESS.matches(value)) {
                throw InvalidValue(AccountErrors.ADDRESS_INVALID)
            }
            if (value in RESERVED) throw InvalidValue(AccountErrors.ADDRESS_RESERVED)
            return PublicAddress(value)
        }

        fun parse(raw: String?): PublicAddress? =
            try {
                of(raw)
            } catch (_: InvalidValue) {
                null
            }
    }
}
