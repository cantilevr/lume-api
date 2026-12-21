package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.error.Refused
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
    approval: Approval?,
    usedAt: Instant?,
    deniedAt: Instant?,
    val version: Long,
) {
    var approval = approval
        private set
    var usedAt = usedAt
        private set
    var deniedAt = deniedAt
        private set

    private val isAnswered: Boolean get() = approval != null || deniedAt != null

    val deadSince: Instant
        get() = listOfNotNull(deniedAt, usedAt, approval?.codeExpiresAt).minOrNull() ?: expiresAt

    fun isPending(now: Instant): Boolean = !isAnswered && !isExpired(now)

    fun checkPending(now: Instant) {
        if (isAnswered) throw Refused(IdentityErrors.AUTHORIZATION_ANSWERED)
        if (isExpired(now)) throw Refused(IdentityErrors.AUTHORIZATION_EXPIRED)
    }

    private fun isExpired(now: Instant): Boolean = !now.isBefore(expiresAt)

    fun approve(
        connection: ConnectionId,
        codeHash: TokenHash,
        now: Instant,
    ) {
        checkPending(now)
        approval = Approval(connection, codeHash, now + CODE_LIFETIME)
    }

    fun deny(now: Instant) {
        checkPending(now)
        deniedAt = now
    }

    fun redeem(
        connection: Connection,
        clientId: ClientIdentifier,
        redirectUri: String,
        verifier: CodeVerifier,
        now: Instant,
    ) {
        val approval = checkNotNull(approval) { "$id has no code" }
        if (usedAt != null) throw OAuthCodeReused(connection.account, connection.id)
        val redeemable =
            clientId == request.clientId &&
                redirectUri == request.redirectUri.value &&
                now.isBefore(approval.codeExpiresAt) &&
                request.codeChallenge.verifies(verifier) &&
                !connection.isEnded
        if (!redeemable) throw Refused(IdentityErrors.OAUTH_CODE_INVALID)
        usedAt = now
    }

    companion object {
        val LIFETIME: Duration = Duration.ofMinutes(10)
        val CODE_LIFETIME: Duration = Duration.ofMinutes(1)
        val KEPT_DEAD: Duration = Duration.ofDays(1)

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
