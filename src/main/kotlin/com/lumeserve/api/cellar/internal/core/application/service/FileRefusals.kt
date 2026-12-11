package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.shared.InvalidValue

/** Puts `FileIntake`'s refusals, which name no field, on the request's own. */
object FileRefusals {
    fun <T> onField(
        field: (code: String) -> String,
        intake: () -> T,
    ): T {
        val result = runCatching(intake)
        val refused = result.exceptionOrNull() as? InvalidValue ?: return result.getOrThrow()
        throw Invalid(
            listOf(FieldError(field(refused.code), ErrorCode(refused.code), refused.params)),
        )
    }
}
