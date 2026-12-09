package com.lumeserve.api.platform.web

sealed interface ValueSchema {
    val name: String
    val codes: Map<String, String>

    fun codeOf(rule: String): String = codes[rule] ?: "$name.$rule"

    data class Text(
        override val name: String,
        val minLength: Int? = null,
        val maxLength: Int? = null,
        val format: String? = null,
        val pattern: String? = null,
        val values: List<String>? = null,
        override val codes: Map<String, String> = emptyMap(),
    ) : ValueSchema

    data class Number(
        override val name: String,
        val minimum: Long? = null,
        val maximum: Long? = null,
        override val codes: Map<String, String> = emptyMap(),
    ) : ValueSchema

    data class ListOf(
        override val name: String,
        val items: String,
        val minItems: Int,
        val maxItems: Int,
        val unique: Boolean,
        override val codes: Map<String, String> = emptyMap(),
    ) : ValueSchema

    data class Fields(
        override val name: String,
        val fields: Map<String, ValueSchema>,
        override val codes: Map<String, String> = emptyMap(),
    ) : ValueSchema
}
