package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.time.Duration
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
    lastUsedAt: Instant?,
    rotatedAt: Instant?,
    val version: Long,
) {
    var lastUsedAt = lastUsedAt
        private set
    var rotatedAt = rotatedAt
        private set

    val lastUse: Instant get() = lastUsedAt ?: rotatedAt ?: createdAt

    fun isLive(now: Instant): Boolean = rotatedAt == null && expiresAt.isAfter(now)

    fun isInReuseGrace(now: Instant): Boolean {
        val rotated = rotatedAt ?: return false
        return now.isBefore(rotated + REUSE_GRACE)
    }

    fun isTouchDue(now: Instant): Boolean {
        val last = lastUsedAt
        return last == null || !now.isBefore(last + TOUCH_INTERVAL)
    }

    fun touch(now: Instant): Boolean {
        if (!isTouchDue(now)) return false
        lastUsedAt = now
        return true
    }

    fun rotate(now: Instant) {
        check(kind == OAuthTokenKind.REFRESH) { "$id is an access token" }
        check(isLive(now)) { "$id isn't live" }
        rotatedAt = now
    }

    companion object {
        val TOUCH_INTERVAL: Duration = Duration.ofHours(1)
        val REUSE_GRACE: Duration = Duration.ofSeconds(10)
        val KEPT_EXPIRED: Duration = Duration.ofDays(1)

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
