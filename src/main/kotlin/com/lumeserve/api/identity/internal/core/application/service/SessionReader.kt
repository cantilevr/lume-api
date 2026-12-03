package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.SessionRepository
import com.lumeserve.api.identity.internal.core.domain.Session
import com.lumeserve.api.identity.internal.core.domain.TokenHash
import com.lumeserve.api.platform.command.OutsideAccount
import org.springframework.transaction.annotation.Transactional
import org.springframework.stereotype.Service
import java.time.Clock

@Service
class SessionReader(
    private val sessions: SessionRepository,
    private val clock: Clock,
) {
    @Transactional(readOnly = true)
    @OutsideAccount
    fun active(hash: TokenHash): Session? =
        sessions.findByTokenHash(hash)?.takeIf { it.isActive(clock.instant()) }
}
