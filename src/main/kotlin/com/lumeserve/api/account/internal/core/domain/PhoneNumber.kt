package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.shared.InvalidValue

@JvmInline
value class PhoneNumber private constructor(
    val international: String,
) {
    override fun toString() = "PhoneNumber(***)"

    companion object {
        const val SPEC_PATTERN = """^ *\+ *[1-9]( *[0-9]){7,14} *$"""

        private val INTERNATIONAL = Regex("""\+[1-9][0-9]{7,14}""")

        fun of(raw: String?): PhoneNumber {
            val value = raw.orEmpty().replace(" ", "")
            if (!INTERNATIONAL.matches(value)) throw InvalidValue(AccountErrors.WHATSAPP_INVALID)
            return PhoneNumber(value)
        }
    }
}
