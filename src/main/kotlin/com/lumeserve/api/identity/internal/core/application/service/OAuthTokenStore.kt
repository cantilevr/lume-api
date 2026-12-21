package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.ConnectionRepository
import com.lumeserve.api.identity.internal.core.application.port.OAuthTokenRepository
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.OAuthToken
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenId
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenReused
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.security.OAuthClientId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant

@Service
class OAuthTokenStore(
    private val tokens: OAuthTokenRepository,
    private val connections: ConnectionRepository,
    private val clock: Clock,
) {
    @Transactional
    @OutsideAccount
    fun refresh(
        value: OAuthTokenValue,
        client: OAuthClientId,
    ): IssuedTokens {
        val token =
            tokens.findByHash(value.hash(), OAuthTokenKind.REFRESH)?.let { tokens.lock(it.id) }
                ?: throw tokenInvalid()
        val connection =
            connections
                .findAcrossAccounts(token.connection)
                ?.takeIf { it.client == client && !it.isEnded } ?: throw tokenInvalid()
        val now = clock.instant()
        checkRotatable(token, connection, now)
        token.rotate(now)
        check(tokens.update(token)) { "${token.id} changed while it was being rotated" }
        val pair = OAuthToken.pair(connection.id, now)
        tokens.insert(pair.access)
        tokens.insert(pair.refresh)
        return IssuedTokens.of(pair)
    }

    @Transactional
    @OutsideAccount
    fun touch(id: OAuthTokenId): Boolean {
        val now = clock.instant()
        val token = tokens.lock(id)?.takeIf { it.isLive(now) && it.touch(now) } ?: return false
        check(tokens.update(token)) { "$id changed while it was being touched" }
        return true
    }

    private fun checkRotatable(
        token: OAuthToken,
        connection: Connection,
        now: Instant,
    ) {
        if (!token.expiresAt.isAfter(now) || token.isInReuseGrace(now)) throw tokenInvalid()
        if (token.rotatedAt != null) throw OAuthTokenReused(connection.account, connection.id)
    }

    private fun tokenInvalid() = Refused(IdentityErrors.OAUTH_TOKEN_INVALID)
}
