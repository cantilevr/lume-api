package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.domain.IssuedPair
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import java.time.Duration

class IssuedTokens(
    val access: OAuthTokenValue,
    val refresh: OAuthTokenValue,
    val expiresIn: Duration,
) {
    companion object {
        fun of(pair: IssuedPair) =
            IssuedTokens(pair.accessValue, pair.refreshValue, OAuthTokenKind.ACCESS.lifetime)
    }
}
