package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@JvmInline
value class OAuthTokenId(
    val value: UUID,
) {
    override fun toString() = "oauth-token:$value"
}

class IssuedPair(
    val access: OAuthToken,
    val accessValue: OAuthTokenValue,
    val refresh: OAuthToken,
    val refreshValue: OAuthTokenValue,
)

class OAuthToken(
    val id: OAuthTokenId,
    val connection: ConnectionId,
    val kind: OAuthTokenKind,
    val tokenHash: TokenHash,
    val createdAt: Instant,
    val expiresAt: Instant,
    val lastUsedAt: Instant?,
    rotatedAt: Instant?,
    val version: Long,
) {
    var rotatedAt = rotatedAt
        private set

    fun isLive(now: Instant): Boolean = rotatedAt == null && expiresAt.isAfter(now)

    fun rotate(now: Instant) {
        check(kind == OAuthTokenKind.REFRESH) { "$id is an access token" }
        check(isLive(now)) { "$id isn't live" }
        rotatedAt = now
    }

    companion object {
        fun pair(
            connection: ConnectionId,
            now: Instant,
        ): IssuedPair {
            val accessValue = OAuthTokenValue.generate(OAuthTokenKind.ACCESS)
            val refreshValue = OAuthTokenValue.generate(OAuthTokenKind.REFRESH)
            return IssuedPair(
                issue(connection, accessValue, now),
                accessValue,
                issue(connection, refreshValue, now),
                refreshValue,
            )
        }

        private fun issue(
            connection: ConnectionId,
            value: OAuthTokenValue,
            now: Instant,
        ) = OAuthToken(
            OAuthTokenId(UuidV7.next(Clock.fixed(now, ZoneOffset.UTC))),
            connection,
            value.kind,
            value.hash(),
            createdAt = now,
            expiresAt = now + value.kind.lifetime,
            lastUsedAt = null,
            rotatedAt = null,
            version = 0,
        )
    }
}
