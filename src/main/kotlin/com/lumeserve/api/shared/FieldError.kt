package com.lumeserve.api.shared

data class FieldError(
    val field: String,
    val code: ErrorCode,
    val params: Map<String, Any?> = emptyMap(),
)
