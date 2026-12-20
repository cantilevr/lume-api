package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@JvmInline
value class AuthorizationId(
    val value: UUID,
) {
    override fun toString() = "authorization:$value"
}

data class AuthorizationRequest(
    val clientId: ClientIdentifier,
    val clientName: ClientName,
    val document: ClientDocument?,
    val redirectUri: RedirectUri,
    val codeChallenge: CodeChallenge,
    val state: String?,
) {
    companion object {
        const val STATE_MAX = 1_000
        private val STATE = Regex("[\\x20-\\x7E]{0,$STATE_MAX}")

        fun isState(value: String): Boolean = STATE.matches(value)
    }
}

class Approval(
    val connection: ConnectionId,
    val codeHash: TokenHash,
    val codeExpiresAt: Instant,
)

class Authorization(
    val id: AuthorizationId,
    val request: AuthorizationRequest,
    val createdAt: Instant,
    val expiresAt: Instant,
    val approval: Approval?,
    val usedAt: Instant?,
    val deniedAt: Instant?,
    val version: Long,
) {
    fun isPending(now: Instant): Boolean =
        approval == null && deniedAt == null && now.isBefore(expiresAt)

    companion object {
        val LIFETIME: Duration = Duration.ofMinutes(10)

        fun start(
            request: AuthorizationRequest,
            now: Instant,
        ) = Authorization(
            AuthorizationId(UuidV7.next(Clock.fixed(now, ZoneOffset.UTC))),
            request,
            createdAt = now,
            expiresAt = now + LIFETIME,
            approval = null,
            usedAt = null,
            deniedAt = null,
            version = 0,
        )
    }
}
