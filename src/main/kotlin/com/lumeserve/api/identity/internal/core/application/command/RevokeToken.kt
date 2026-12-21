package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.ConnectionStore
import com.lumeserve.api.identity.internal.core.application.service.OAuthClientReader
import com.lumeserve.api.identity.internal.core.application.service.OAuthTokenReader
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.shared.InvalidValue
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class RevokeToken(
    private val clients: OAuthClientReader,
    private val reader: OAuthTokenReader,
    private val connections: ConnectionStore,
) : CommandUseCase<RevokeToken.Command, Unit> {
    override val permission = IdentityPermissions.OAUTH_TOKENS_REVOKE

    override fun execute(input: Command) {
        val token = input.token ?: return
        val client = clientOf(input.clientId) ?: return
        val connection = reader.liveConnectionOf(token, client.id) ?: return
        connections.end(connection.account, connection.id, ConnectionEndReason.REVOKED)
    }

    private fun clientOf(raw: String): OAuthClient? {
        val clientId =
            try {
                ClientIdentifier.parse(raw)
            } catch (_: InvalidValue) {
                return null
            }
        return clients.byClientId(clientId)
    }

    data class Command(
        val token: OAuthTokenValue?,
        val clientId: String,
    ) : PlatformCommand<Unit>
}
