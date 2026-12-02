package com.lumeserve.api.platform.error

import com.lumeserve.api.shared.InvalidValue

class Fields {
    private val errors = mutableListOf<FieldError>()

    fun <T : Any> field(
        name: String,
        build: () -> T,
    ): T? =
        try {
            build()
        } catch (invalid: InvalidValue) {
            errors += FieldError(name, ErrorCode(invalid.code), invalid.params)
            null
        }

    fun orThrow() {
        if (errors.isNotEmpty()) throw Invalid(errors.toList())
    }
}
