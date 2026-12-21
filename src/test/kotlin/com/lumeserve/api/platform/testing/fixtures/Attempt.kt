package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.error.Refusal

fun <R> attempt(block: () -> R): Result<R> =
    try {
        Result.success(block())
    } catch (refusal: Refusal) {
        Result.failure(refusal)
    }

fun refusalCode(result: Result<*>): String? = (result.exceptionOrNull() as? Refusal)?.code?.key

fun refusalParams(result: Result<*>): Map<String, Any?>? =
    (result.exceptionOrNull() as? Refusal)?.params
