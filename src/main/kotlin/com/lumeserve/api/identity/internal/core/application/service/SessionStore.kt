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
    ): Opened {
        val link = links.findByTokenHash(token.hash()) ?: refuseInvalid()
        val now = clock.instant()
        link.use(now)
        if (!links.update(link)) refuseInvalid()
        val sessionToken = Token.generate()
        val session = Session.open(link.person, sessionToken.hash(), userAgent, now)
        sessions.insert(session)
        return Opened(sessionToken, session.expiresAt)
    }

    @Transactional
    @OutsideAccount
    fun signOut(id: SessionId) {
        val session = sessions.lock(id)?.takeIf { it.endedAt == null } ?: return
        session.end(clock.instant())
        check(sessions.update(session)) { "$id changed while it was being ended" }
    }

    @Transactional
    @OutsideAccount
    fun touch(id: SessionId): Boolean {
        val now = clock.instant()
        val session = sessions.lock(id)?.takeIf { it.isActive(now) } ?: return false
        if (!session.touch(now)) return false
        check(sessions.update(session)) { "$id changed while it was being touched" }
        return true
    }

    private fun refuseInvalid(): Nothing = throw Unauthenticated(IdentityErrors.LINK_INVALID)

    class Opened(
        val token: Token,
        val expiresAt: Instant,
    )
}
