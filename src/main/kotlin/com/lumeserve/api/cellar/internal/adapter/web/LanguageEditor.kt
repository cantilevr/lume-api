package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.shared.Language
import java.beans.PropertyEditorSupport

class LanguageEditor : PropertyEditorSupport() {
    override fun setAsText(text: String) {
        value = requireNotNull(Language.entries.firstOrNull { it.key == text }) { "not a language" }
    }
}
