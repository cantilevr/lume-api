package com.lumeserve.api.shared

class InvalidValue(
    val code: String,
    val params: Map<String, Any?> = emptyMap(),
) : RuntimeException(code)
