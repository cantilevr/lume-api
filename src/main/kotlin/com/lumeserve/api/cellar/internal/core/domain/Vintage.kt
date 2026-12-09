package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.shared.InvalidValue
import java.time.Year

@JvmInline
value class Vintage private constructor(
    val year: Int,
) {
    companion object {
        const val MIN = 1800

        fun of(
            raw: Int,
            today: Year,
        ): Vintage {
            if (raw < MIN || raw > today.value) {
                throw InvalidValue(
                    CellarErrors.VINTAGE_INVALID,
                    mapOf("min" to MIN, "max" to today.value),
                )
            }
            return Vintage(raw)
        }

        fun stored(year: Int): Vintage = Vintage(year)
    }
}
