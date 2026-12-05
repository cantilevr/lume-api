package com.lumeserve.api.platform.web

data class ValueSchema(
    val name: String,
    val minLength: Int? = null,
    val maxLength: Int? = null,
    val format: String? = null,
    val pattern: String? = null,
    val values: List<String>? = null,
    val maximum: Long? = null,
    val codes: Map<String, String> = emptyMap(),
) {
    val isNumber get() = maximum != null

    fun codeOf(rule: String): String = codes[rule] ?: "$name.$rule"
}
