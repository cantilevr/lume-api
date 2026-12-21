package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Refused
import org.springframework.http.HttpStatus

object OAuthErrors {
    private const val INVALID_REDIRECT_URI = "invalid_redirect_uri"
    private const val INVALID_CLIENT_METADATA = "invalid_client_metadata"
    private const val TEMPORARILY_UNAVAILABLE = "temporarily_unavailable"
    private const val INVALID_REQUEST = "invalid_request"
    private const val INVALID_TARGET = "invalid_target"
    private const val INVALID_CLIENT = "invalid_client"
    private const val INVALID_GRANT = "invalid_grant"
    private const val UNSUPPORTED_GRANT_TYPE = "unsupported_grant_type"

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

    fun ofRefused(refused: Refused): OAuthError? {
        val badRequest = HttpStatus.BAD_REQUEST.value()
        return when (refused.code.key) {
            IdentityErrors.OAUTH_REQUEST_INVALID -> {
                OAuthError(badRequest, INVALID_REQUEST, refused.params["parameter"]?.toString())
            }

            IdentityErrors.OAUTH_RESOURCE_INVALID -> {
                OAuthError(badRequest, INVALID_TARGET)
            }

            IdentityErrors.OAUTH_GRANT_TYPE_UNSUPPORTED -> {
                OAuthError(badRequest, UNSUPPORTED_GRANT_TYPE)
            }

            IdentityErrors.OAUTH_CLIENT_UNKNOWN -> {
                OAuthError(HttpStatus.UNAUTHORIZED.value(), INVALID_CLIENT)
            }

            IdentityErrors.OAUTH_CODE_INVALID, IdentityErrors.OAUTH_TOKEN_INVALID -> {
                OAuthError(badRequest, INVALID_GRANT)
            }

            else -> {
                null
            }
        }
    }
}
