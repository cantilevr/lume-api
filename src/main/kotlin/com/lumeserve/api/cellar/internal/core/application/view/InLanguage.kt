package com.lumeserve.api.cellar.internal.core.application.view

import com.lumeserve.api.shared.Language

/** A public view, with the one language it's shown in, so the response says which. */
data class InLanguage<T>(
    val language: Language,
    val value: T,
)
