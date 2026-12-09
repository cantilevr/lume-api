package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.shared.InvalidValue

@JvmInline
value class Region private constructor(
    val value: String,
) {
    companion object {
        const val MAX = 120

        fun of(raw: String?): Region? {
            val text = raw.orEmpty().trim()
            if (text.isEmpty()) return null
            if (text.length > MAX) {
                throw InvalidValue(CellarErrors.REGION_TOO_LONG, mapOf("max" to MAX))
            }
            return Region(text)
        }
    }
}
