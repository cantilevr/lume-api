package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.security.OAuthClientId
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class Connection(
    val id: ConnectionId,
    val account: AccountId,
    val person: PersonId,
    val client: OAuthClientId,
    val redirectUri: RedirectUri,
    val createdAt: Instant,
    endedAt: Instant?,
    endReason: ConnectionEndReason?,
    val version: Long,
) {
    var endedAt = endedAt
        private set
    var endReason = endReason
        private set

    val isEnded: Boolean get() = endedAt != null

    fun end(
        reason: ConnectionEndReason,
        now: Instant,
    ) {
        check(!isEnded) { "$id has already ended" }
        endedAt = now
        endReason = reason
    }

    companion object {
        val KEPT_INACTIVE: Duration = Duration.ofDays(30)

        fun open(
            account: AccountId,
            person: PersonId,
            client: OAuthClientId,
            redirectUri: RedirectUri,
            now: Instant,
        ) = Connection(
            ConnectionId(UuidV7.next(Clock.fixed(now, ZoneOffset.UTC))),
            account,
            person,
            client,
            redirectUri,
            createdAt = now,
            endedAt = null,
            endReason = null,
            version = 0,
        )
    }
}
