package com.lumeserve.api.shared

data class ValueSchema(
    val name: String,
    val minLength: Int? = null,
    val maxLength: Int? = null,
    val format: String? = null,
    val pattern: String? = null,
    val values: List<String>? = null,
)
