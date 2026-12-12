package com.lumeserve.api.cellar.internal.core.application.port

enum class SuggestionField {
    PRODUCER,
    REGION,
    GRAPE,
    ;

    val key: String = name.lowercase()

    companion object {
        fun of(key: String): SuggestionField? = entries.firstOrNull { it.key == key }
    }
}
