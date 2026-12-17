package com.lumeserve.api.cellar.internal.core.application.view

import com.lumeserve.api.shared.Language

data class InLanguage<T>(
    val language: Language,
    val value: T,
)
