package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.core.application.port.OAuthTokenRepository
import com.lumeserve.api.identity.internal.core.domain.OAuthToken
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenId
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.TokenHash
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.security.ConnectionId
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional

@TestComponent
class OAuthTokenRows(
    private val tokens: OAuthTokenRepository,
) {
    @Transactional(readOnly = true)
    @OutsideAccount
    fun findByHash(
        hash: TokenHash,
        kind: OAuthTokenKind,
    ): OAuthToken? = tokens.findByHash(hash, kind)

    @Transactional
    @OutsideAccount
    fun lock(id: OAuthTokenId): OAuthToken? = tokens.lock(id)

    @Transactional
    @OutsideAccount
    fun insert(token: OAuthToken) = tokens.insert(token)

    @Transactional
    @OutsideAccount
    fun update(token: OAuthToken): Boolean = tokens.update(token)

    @Transactional
    @OutsideAccount
    fun deleteOf(connections: Collection<ConnectionId>): Int = tokens.deleteOf(connections)
}
