package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.shared.Language
import java.util.Locale

/** The languages an `Accept-Language` header accepts, in order of `q`, each by its primary tag. */
object AcceptedLanguages {
    /** None for a header that's missing or can't be read: a buyer's browser is never refused for it. */
    fun of(header: String?): List<Language> {
        if (header.isNullOrBlank()) return emptyList()
        val ranges =
            try {
                Locale.LanguageRange.parse(header)
            } catch (_: IllegalArgumentException) {
                return emptyList()
            }
        return ranges
            .filter { it.weight > 0.0 }
            .mapNotNull { range ->
                val tag = range.range.substringBefore('-')
                Language.entries.firstOrNull { it.key == tag }
            }.distinct()
    }
}
