package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.shared.MagicLinkId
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

class MagicLink(
    val id: MagicLinkId,
    val person: PersonId,
    val purpose: LinkPurpose,
    val createdAt: Instant,
    tokenHash: TokenHash?,
    issuedAt: Instant?,
    expiresAt: Instant?,
    usedAt: Instant?,
    cancelledAt: Instant?,
    val version: Long,
) {
    var tokenHash = tokenHash
        private set
    var issuedAt = issuedAt
        private set
    var expiresAt = expiresAt
        private set
    var usedAt = usedAt
        private set
    var cancelledAt = cancelledAt
        private set

    val isOpen: Boolean get() = usedAt == null && cancelledAt == null

    fun isLive(now: Instant): Boolean = isOpen && expiresAt?.isAfter(now) == true

    val deadSince: Instant
        get() =
            listOfNotNull(
                usedAt,
                cancelledAt,
                expiresAt,
                (createdAt + NEVER_ISSUED).takeIf { issuedAt == null },
            ).min()

    fun isDead(now: Instant): Boolean = !deadSince.isAfter(now)

    fun use(now: Instant) {
        if (!isLive(now)) throw Unauthenticated(IdentityErrors.LINK_INVALID)
        usedAt = now
    }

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
        val NEVER_ISSUED: Duration = Duration.ofDays(1)
        val KEPT_DEAD: Duration = Duration.ofDays(1)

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
