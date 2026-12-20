package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.service.IssuedTokens
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy
import tools.jackson.databind.annotation.JsonNaming

@JsonNaming(SnakeCaseStrategy::class)
data class TokenResponse(
    val accessToken: String,
    val tokenType: String,
    val expiresIn: Long,
    val refreshToken: String,
) {
    override fun toString() = "TokenResponse(***)"

    companion object {
        private const val BEARER = "Bearer"

        fun of(tokens: IssuedTokens) =
            TokenResponse(
                tokens.access.value,
                BEARER,
                tokens.expiresIn.seconds,
                tokens.refresh.value,
            )
    }
}
