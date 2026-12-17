package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.shared.Language
import java.util.Locale

object AcceptedLanguages {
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
