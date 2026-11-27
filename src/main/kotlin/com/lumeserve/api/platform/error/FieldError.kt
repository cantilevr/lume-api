package com.lumeserve.api.platform.error

data class FieldError(
    val field: String,
    val code: ErrorCode,
    val params: Map<String, Any?> = emptyMap(),
)
