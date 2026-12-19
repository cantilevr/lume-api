package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.shared.InvalidValue
import java.net.URI

@JvmInline
value class ClientName private constructor(
    val value: String,
) {
    companion object {
        const val MAX = 100

        fun of(raw: String?): ClientName {
            val value = raw.orEmpty().trim()
            if (value.isEmpty() || value.length > MAX || value.any(Char::isISOControl)) {
                throw InvalidValue(IdentityErrors.OAUTH_CLIENT_NAME_INVALID, mapOf("max" to MAX))
            }
            return ClientName(value)
        }

        fun orHostOf(
            raw: String?,
            uri: String,
        ): ClientName = if (raw.isNullOrBlank()) of(URI(uri).host.take(MAX)) else of(raw)
    }
}
