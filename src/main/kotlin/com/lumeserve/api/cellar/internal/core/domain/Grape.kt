package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.shared.InvalidValue

@JvmInline
value class Grape private constructor(
    val value: String,
) {
    companion object {
        const val MAX = 120

        fun of(raw: String?): Grape {
            val text = raw.orEmpty().trim()
            if (text.isEmpty()) throw InvalidValue(CellarErrors.GRAPE_REQUIRED)
            if (text.length > MAX) {
                throw InvalidValue(CellarErrors.GRAPE_TOO_LONG, mapOf("max" to MAX))
            }
            return Grape(text)
        }
    }
}
