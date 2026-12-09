package com.lumeserve.api.shared

@JvmInline
value class Languages private constructor(
    val values: List<Language>,
) {
    val main: Language get() = values.first()

    fun has(language: Language): Boolean = language in values

    companion object {
        val DEFAULT = Languages(listOf(Language.PT))

        fun of(values: List<Language>?): Languages =
            when {
                values.isNullOrEmpty() -> {
                    throw InvalidValue(SharedErrors.LANGUAGES_REQUIRED)
                }

                values.toSet().size < values.size -> {
                    throw InvalidValue(SharedErrors.LANGUAGES_DUPLICATE)
                }

                else -> {
                    Languages(values.toList())
                }
            }
    }
}
