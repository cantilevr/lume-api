package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.AuthorizationRepository
import com.lumeserve.api.identity.internal.core.application.view.AuthorizationView
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.error.NotFound
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class AuthorizationReader(
    private val authorizations: AuthorizationRepository,
    private val clock: Clock,
) {
    @Transactional(readOnly = true)
    @OutsideAccount
    fun get(id: AuthorizationId): AuthorizationView {
        val authorization =
            authorizations.find(id) ?: throw NotFound(IdentityErrors.AUTHORIZATION_NOT_FOUND)
        authorization.checkPending(clock.instant())
        return AuthorizationView.from(authorization)
    }
}
