package com.lumeserve.api.shared

import java.text.Normalizer
import java.util.Locale

private val MARKS = Regex("""\p{M}+""")

fun String.folded(): String =
    Normalizer
        .normalize(this, Normalizer.Form.NFD)
        .replace(MARKS, "")
        .lowercase(Locale.ROOT)
