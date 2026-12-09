package com.lumeserve.api.shared

class InvalidValue(
    val code: String,
    val params: Map<String, Any?> = emptyMap(),
    val at: String? = null,
) : RuntimeException(code)
