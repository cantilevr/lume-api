package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.shared.InvalidValue

@JvmInline
value class Producer private constructor(
    val value: String,
) {
    companion object {
        const val MAX = 120

        fun of(raw: String?): Producer? {
            val text = raw.orEmpty().trim()
            if (text.isEmpty()) return null
            if (text.length > MAX) {
                throw InvalidValue(CellarErrors.PRODUCER_TOO_LONG, mapOf("max" to MAX))
            }
            return Producer(text)
        }
    }
}
