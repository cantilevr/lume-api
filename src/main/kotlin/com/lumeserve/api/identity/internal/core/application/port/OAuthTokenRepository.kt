package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.internal.core.domain.OAuthToken
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenId
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.TokenHash
import com.lumeserve.api.platform.security.ConnectionId
import java.time.Instant

interface OAuthTokenRepository {
    fun findByHash(
        hash: TokenHash,
        kind: OAuthTokenKind,
    ): OAuthToken?

    fun lock(id: OAuthTokenId): OAuthToken?

    fun insert(token: OAuthToken)

    fun update(token: OAuthToken): Boolean

    fun deleteOf(connections: Collection<ConnectionId>): Int

    fun deleteExpired(now: Instant): Int

    fun deleteOrphaned(): Int
}
