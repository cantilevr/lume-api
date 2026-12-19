package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.PlatformErrors
import org.springframework.http.HttpStatus

object OAuthErrors {
    private const val INVALID_REDIRECT_URI = "invalid_redirect_uri"
    private const val INVALID_CLIENT_METADATA = "invalid_client_metadata"
    private const val TEMPORARILY_UNAVAILABLE = "temporarily_unavailable"

    val MALFORMED_REGISTRATION =
        OAuthError(
            HttpStatus.BAD_REQUEST.value(),
            INVALID_CLIENT_METADATA,
            PlatformErrors.REQUEST_MALFORMED,
        )
    val TOO_MANY = OAuthError(HttpStatus.TOO_MANY_REQUESTS.value(), TEMPORARILY_UNAVAILABLE)

    fun ofRegistration(invalid: Invalid): OAuthError {
        val codes = invalid.errors.map { it.code.key }
        val error =
            if (codes.all { it == IdentityErrors.OAUTH_REDIRECT_INVALID }) {
                INVALID_REDIRECT_URI
            } else {
                INVALID_CLIENT_METADATA
            }
        return OAuthError(HttpStatus.BAD_REQUEST.value(), error, codes.distinct().joinToString(" "))
    }
}
