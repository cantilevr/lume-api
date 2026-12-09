package com.lumeserve.api.platform.error

import com.lumeserve.api.platform.web.Change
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
            errors +=
                FieldError(
                    invalid.at?.let { "$name.$it" } ?: name,
                    ErrorCode(invalid.code),
                    invalid.params,
                )
            null
        }

    @Suppress("UNCHECKED_CAST")
    fun <R> change(
        name: String,
        change: Change<String?>,
        build: (String?) -> R,
    ): Change<R>? =
        when (change) {
            Change.Keep -> {
                Change.Keep
            }

            is Change.Set -> {
                field(name) { Change.Set(build(change.value)) }
            }

            Change.Clear -> {
                field(
                    name,
                ) { build(null)?.let { Change.Set(it) } ?: Change.Clear } as Change<R>?
            }
        }

    fun orThrow() {
        if (errors.isNotEmpty()) throw Invalid(errors.toList())
    }
}
