package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.OAuthTokenRepository
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenId
import com.lumeserve.api.platform.command.OutsideAccount
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class OAuthTokenStore(
    private val tokens: OAuthTokenRepository,
    private val clock: Clock,
) {
    @Transactional
    @OutsideAccount
    fun touch(id: OAuthTokenId): Boolean {
        val now = clock.instant()
        val token = tokens.lock(id)?.takeIf { it.isLive(now) && it.touch(now) } ?: return false
        check(tokens.update(token)) { "$id changed while it was being touched" }
        return true
    }
}
