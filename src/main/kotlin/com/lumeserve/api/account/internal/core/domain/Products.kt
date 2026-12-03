package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Module
import com.lumeserve.api.shared.ValueSchema

object Products {
    val schema =
        ValueSchema(
            "account.product",
            values = Module.entries.filter { it.isProduct }.map { it.key },
        )

    fun of(raw: String?): Module {
        if (raw.isNullOrBlank()) throw InvalidValue(AccountErrors.PRODUCT_REQUIRED)
        return Module.ofKey(raw)?.takeIf { it.isProduct }
            ?: throw InvalidValue(AccountErrors.PRODUCT_INVALID, mapOf("product" to raw))
    }
}
