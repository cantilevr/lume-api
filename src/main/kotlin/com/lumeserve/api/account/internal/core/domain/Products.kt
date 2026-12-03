package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Module

object Products {
    val keys: List<String> = Module.entries.filter { it.isProduct }.map { it.key }

    fun of(raw: String?): Module {
        if (raw.isNullOrBlank()) throw InvalidValue(AccountErrors.PRODUCT_REQUIRED)
        return Module.ofKey(raw)?.takeIf { it.isProduct }
            ?: throw InvalidValue(AccountErrors.PRODUCT_INVALID, mapOf("product" to raw))
    }
}
