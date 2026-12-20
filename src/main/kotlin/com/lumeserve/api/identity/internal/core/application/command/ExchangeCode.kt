package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.AuthorizationStore
import com.lumeserve.api.identity.internal.core.application.service.ConnectionStore
import com.lumeserve.api.identity.internal.core.application.service.IssuedTokens
import com.lumeserve.api.identity.internal.core.application.service.OAuthClientReader
import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.CodeVerifier
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthCodeReused
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.shared.InvalidValue
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class ExchangeCode(
    private val clients: OAuthClientReader,
    private val authorizations: AuthorizationStore,
    private val connections: ConnectionStore,
    private val issuer: OAuthIssuer,
) : CommandUseCase<ExchangeCode.Command, IssuedTokens> {
    override val permission = IdentityPermissions.OAUTH_TOKENS_ISSUE

    override fun execute(input: Command): IssuedTokens {
        checkResource(input.resource)
        val client = clientOf(input.clientId)
        try {
            return authorizations.redeem(
                input.code,
                client.clientId,
                input.redirectUri,
                input.verifier,
            )
        } catch (reused: OAuthCodeReused) {
            connections.end(reused.account, reused.connection, ConnectionEndReason.REFRESH_REUSED)
            throw Refused(IdentityErrors.OAUTH_CODE_INVALID)
        }
    }

    private fun checkResource(resource: String?) {
        if (resource != null && resource != issuer.resource) {
            throw Refused(IdentityErrors.OAUTH_RESOURCE_INVALID)
        }
    }

    private fun clientOf(raw: String): OAuthClient {
        val clientId =
            try {
                ClientIdentifier.parse(raw)
            } catch (_: InvalidValue) {
                null
            }
        return clientId?.let(clients::byClientId)
            ?: throw Refused(IdentityErrors.OAUTH_CLIENT_UNKNOWN)
    }

    data class Command(
        val code: Token,
        val clientId: String,
        val redirectUri: String,
        val verifier: CodeVerifier,
        val resource: String?,
    ) : PlatformCommand<IssuedTokens>
}
