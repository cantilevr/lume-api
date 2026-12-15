package com.lumeserve.api.listing

import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages

@ConsistentCopyVisibility
data class TranslatedText private constructor(
    val values: Map<Language, String>,
) {
    /** In that language, else in the account's others, the main one first; never in one it removed. */
    fun shownIn(
        language: Language,
        languages: Languages,
    ): String? =
        (listOf(language) + languages.values)
            .filter { languages.has(it) }
            .firstNotNullOfOrNull { values[it] }

    companion object {
        fun of(
            values: Map<Language, String?>?,
            max: Int,
            tooLong: String,
        ): TranslatedText? {
            val texts = trimmed(values.orEmpty())
            texts.entries.firstOrNull { it.value.length > max }?.let { (language, _) ->
                throw InvalidValue(tooLong, mapOf("max" to max), at = language.key)
            }
            return texts.takeIf { it.isNotEmpty() }?.let(::TranslatedText)
        }

        private fun trimmed(values: Map<Language, String?>): Map<Language, String> =
            values
                .mapValues { (_, text) -> text.orEmpty().trim() }
                .filterValues { it.isNotEmpty() }
    }
}
