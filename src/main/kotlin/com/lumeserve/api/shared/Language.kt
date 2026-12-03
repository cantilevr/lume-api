package com.lumeserve.api.shared

enum class Language {
    PT,
    EN,
    ;

    val key: String = name.lowercase()

    companion object {
        fun of(raw: String?): Language =
            when {
                raw.isNullOrBlank() -> {
                    throw InvalidValue(SharedErrors.LANGUAGE_REQUIRED)
                }

                else -> {
                    entries.firstOrNull { it.key == raw }
                        ?: throw InvalidValue(SharedErrors.LANGUAGE_INVALID)
                }
            }
    }
}
