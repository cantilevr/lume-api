package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.TextId

@ConsistentCopyVisibility
data class TranslatedText private constructor(
    val id: TextId,
    val values: Map<Language, String>,
) {
    val languages: Set<Language> get() = values.keys

    fun shownIn(
        language: Language,
        languages: Languages,
    ): String? =
        (listOf(language) + languages.values)
            .filter { languages.has(it) }
            .firstNotNullOfOrNull { values[it] }

    companion object {
        fun keeping(
            text: TranslatedText?,
            old: TranslatedText?,
            languages: Languages,
        ): TranslatedText? {
            val hidden = old?.values.orEmpty().filterKeys { !languages.has(it) }
            val values = text?.values.orEmpty() + hidden
            val id = old?.id ?: text?.id
            return id?.takeIf { values.isNotEmpty() }?.let { TranslatedText(it, values) }
        }

        fun of(
            id: TextId,
            values: Map<Language, String?>?,
            max: Int,
            tooLong: String,
        ): TranslatedText? {
            val texts = trimmed(values.orEmpty())
            texts.entries.firstOrNull { it.value.length > max }?.let { (language, _) ->
                throw InvalidValue(tooLong, mapOf("max" to max), at = language.key)
            }
            return texts.takeIf { it.isNotEmpty() }?.let { TranslatedText(id, it) }
        }

        private fun trimmed(values: Map<Language, String?>): Map<Language, String> =
            values
                .mapValues { (_, text) -> text.orEmpty().trim() }
                .filterValues { it.isNotEmpty() }
    }
}
