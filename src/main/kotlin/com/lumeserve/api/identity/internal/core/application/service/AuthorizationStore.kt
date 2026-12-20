package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.AuthorizationRepository
import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.AuthorizationRequest
import com.lumeserve.api.identity.internal.core.domain.ClientDocument
import com.lumeserve.api.identity.internal.core.domain.CodeChallenge
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.error.NotFound
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class AuthorizationStore(
    private val authorizations: AuthorizationRepository,
    private val clock: Clock,
) {
    @Transactional
    @OutsideAccount
    fun start(
        resolved: ResolvedClient,
        redirectUri: RedirectUri,
        challenge: CodeChallenge,
        state: String?,
    ): Authorization {
        val client = resolved.client
        val document =
            if (resolved.fetched) {
                ClientDocument(client.redirectUris, checkNotNull(client.fetchedAt))
            } else {
                null
            }
        val request =
            AuthorizationRequest(
                client.clientId,
                client.name,
                document,
                redirectUri,
                challenge,
                state,
            )
        val authorization = Authorization.start(request, clock.instant())
        authorizations.insert(authorization)
        return authorization
    }

    @Transactional
    @OutsideAccount
    fun deny(id: AuthorizationId): Authorization {
        val authorization =
            authorizations.lock(id) ?: throw NotFound(IdentityErrors.AUTHORIZATION_NOT_FOUND)
        authorization.deny(clock.instant())
        check(authorizations.update(authorization)) { "$id changed while it was being denied" }
        return authorization
    }
}
