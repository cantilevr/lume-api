package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Module

object Products {
    fun of(key: String): Module =
        Module.ofKey(key)?.takeIf { it.isProduct }
            ?: throw InvalidValue(AccountErrors.PRODUCT_UNKNOWN, mapOf("product" to key))
}
