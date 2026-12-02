package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.MagicLinkId
import com.lumeserve.api.shared.PersonId
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

enum class LinkPurpose(
    val lifetime: Duration,
) {
    SIGN_IN(Lifetimes.SIGN_IN),
    INVITE(Lifetimes.INVITE),
}

private object Lifetimes {
    val SIGN_IN: Duration = Duration.ofMinutes(15)
    val INVITE: Duration = Duration.ofDays(7)
}

class MagicLink
    @Suppress("LongParameterList")
    constructor(
        val id: MagicLinkId,
        val person: PersonId,
        val purpose: LinkPurpose,
        val createdAt: Instant,
        tokenHash: TokenHash?,
        issuedAt: Instant?,
        expiresAt: Instant?,
        val usedAt: Instant?,
        cancelledAt: Instant?,
        val version: Long,
    ) {
        var tokenHash = tokenHash
            private set
        var issuedAt = issuedAt
            private set
        var expiresAt = expiresAt
            private set
        var cancelledAt = cancelledAt
            private set

        val isOpen: Boolean get() = usedAt == null && cancelledAt == null

        fun issue(
            hash: TokenHash,
            now: Instant,
        ) {
            check(isOpen) { "$id is used or cancelled, so it can't be issued" }
            tokenHash = hash
            issuedAt = now
            expiresAt = now + purpose.lifetime
        }

        fun cancel(now: Instant) {
            check(isOpen) { "$id is already used or cancelled" }
            cancelledAt = now
        }

        companion object {
            fun request(
                person: PersonId,
                purpose: LinkPurpose,
                now: Instant,
            ) = MagicLink(
                MagicLinkId.new(Clock.fixed(now, ZoneOffset.UTC)),
                person,
                purpose,
                now,
                tokenHash = null,
                issuedAt = null,
                expiresAt = null,
                usedAt = null,
                cancelledAt = null,
                version = 0,
            )
        }
    }
