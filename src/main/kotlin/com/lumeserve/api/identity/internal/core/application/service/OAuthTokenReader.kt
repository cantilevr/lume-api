package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.ConnectionRepository
import com.lumeserve.api.identity.internal.core.application.port.OAuthClientRepository
import com.lumeserve.api.identity.internal.core.application.port.OAuthTokenRepository
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import com.lumeserve.api.platform.command.OutsideAccount
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class OAuthTokenReader(
    private val tokens: OAuthTokenRepository,
    private val connections: ConnectionRepository,
    private val clients: OAuthClientRepository,
    private val clock: Clock,
) {
    @Transactional(readOnly = true)
    @OutsideAccount
    fun active(value: OAuthTokenValue): ActiveOAuthToken? {
        val token =
            tokens
                .findByHash(value.hash(), OAuthTokenKind.ACCESS)
                ?.takeIf { it.isLive(clock.instant()) } ?: return null
        val connection =
            connections.findAcrossAccounts(token.connection)?.takeIf { !it.isEnded } ?: return null
        val client = clients.find(connection.client) ?: return null
        return ActiveOAuthToken(token, connection, client)
    }
}
