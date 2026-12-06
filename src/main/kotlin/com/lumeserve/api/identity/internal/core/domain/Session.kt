package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.shared.PersonId
import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class Session(
    val id: SessionId,
    val person: PersonId,
    val tokenHash: TokenHash,
    val userAgent: String,
    val createdAt: Instant,
    lastUsedAt: Instant,
    endedAt: Instant?,
    val version: Long,
) {
    var lastUsedAt = lastUsedAt
        private set
    var endedAt = endedAt
        private set

    val expiresAt: Instant get() = lastUsedAt + LIFETIME

    val endedSince: Instant get() = endedAt?.let { minOf(it, expiresAt) } ?: expiresAt

    fun isActive(now: Instant): Boolean = endedAt == null && expiresAt.isAfter(now)

    fun isTouchDue(now: Instant): Boolean = !now.isBefore(lastUsedAt + TOUCH_INTERVAL)

    fun touch(now: Instant): Boolean {
        if (!isTouchDue(now)) return false
        lastUsedAt = now
        return true
    }

    fun end(now: Instant) {
        check(endedAt == null) { "$id has already ended" }
        endedAt = now
    }

    companion object {
        const val USER_AGENT_MAX = 512
        val LIFETIME: Duration = Duration.ofDays(30)
        val TOUCH_INTERVAL: Duration = Duration.ofHours(1)
        val KEPT_ENDED: Duration = Duration.ofDays(30)

        fun open(
            person: PersonId,
            tokenHash: TokenHash,
            userAgent: String,
            now: Instant,
        ) = Session(
            SessionId(UuidV7.next(Clock.fixed(now, ZoneOffset.UTC))),
            person,
            tokenHash,
            userAgent.take(USER_AGENT_MAX),
            now,
            lastUsedAt = now,
            endedAt = null,
            version = 0,
        )
    }
}
