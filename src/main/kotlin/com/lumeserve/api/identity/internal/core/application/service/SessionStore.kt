package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.MagicLinkRepository
import com.lumeserve.api.identity.internal.core.application.port.SessionRepository
import com.lumeserve.api.identity.internal.core.domain.Session
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.security.SessionId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant

@Service
class SessionStore(
    private val links: MagicLinkRepository,
    private val sessions: SessionRepository,
    private val clock: Clock,
) {
    @Transactional
    @OutsideAccount
    fun signIn(
        token: Token,
        userAgent: String,
        replacing: SessionId? = null,
    ): Opened {
        val link = links.findByTokenHash(token.hash()) ?: refuseInvalid()
        val now = clock.instant()
        link.use(now)
        if (!links.update(link)) refuseInvalid()
        replacing?.let { end(it, now) }
        val sessionToken = Token.generate()
        val session = Session.open(link.person, sessionToken.hash(), userAgent, now)
        sessions.insert(session)
        return Opened(sessionToken, session.expiresAt)
    }

    @Transactional
    @OutsideAccount
    fun signOut(id: SessionId) = end(id, clock.instant())

    @Transactional
    @OutsideAccount
    fun touch(id: SessionId): Boolean {
        val now = clock.instant()
        val session =
            sessions.lock(id)?.takeIf { it.isActive(now) && it.touch(now) } ?: return false
        check(sessions.update(session)) { "$id changed while it was being touched" }
        return true
    }

    @Transactional
    @OutsideAccount
    fun deleteEnded(): Int = sessions.deleteEnded(clock.instant())

    private fun end(
        id: SessionId,
        now: Instant,
    ) {
        val session = sessions.lock(id)?.takeIf { it.endedAt == null } ?: return
        session.end(now)
        check(sessions.update(session)) { "$id changed while it was being ended" }
    }

    private fun refuseInvalid(): Nothing = throw Unauthenticated(IdentityErrors.LINK_INVALID)

    class Opened(
        val token: Token,
        val expiresAt: Instant,
    )
}
