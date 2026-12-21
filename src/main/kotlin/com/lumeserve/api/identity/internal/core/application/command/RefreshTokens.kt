package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.ConnectionStore
import com.lumeserve.api.identity.internal.core.application.service.IssuedTokens
import com.lumeserve.api.identity.internal.core.application.service.OAuthClientReader
import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import com.lumeserve.api.identity.internal.core.application.service.OAuthTokenReader
import com.lumeserve.api.identity.internal.core.application.service.OAuthTokenStore
import com.lumeserve.api.identity.internal.core.application.service.PersonReader
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenReused
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.limits.LimitRule
import com.lumeserve.api.platform.limits.RateLimits
import com.lumeserve.api.shared.InvalidValue
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class RefreshTokens(
    private val clients: OAuthClientReader,
    private val reader: OAuthTokenReader,
    private val people: PersonReader,
    private val tokens: OAuthTokenStore,
    private val connections: ConnectionStore,
    private val limits: RateLimits,
    private val meters: MeterRegistry,
    private val issuer: OAuthIssuer,
) : CommandUseCase<RefreshTokens.Command, IssuedTokens> {
    override val permission = IdentityPermissions.OAUTH_TOKENS_ISSUE

    override fun execute(input: Command): IssuedTokens {
        checkResource(input.resource)
        val client = clientOf(input.clientId)
        val connection = reader.connectionOf(input.refresh, client.id) ?: throw tokenInvalid()
        take(connection)
        checkConnected(connection)
        try {
            return tokens.refresh(input.refresh, client.id)
        } catch (reused: OAuthTokenReused) {
            connections.end(reused.account, reused.connection, ConnectionEndReason.REFRESH_REUSED)
            throw tokenInvalid()
        }
    }

    private fun checkConnected(connection: Connection) {
        if (connection.isEnded) throw tokenInvalid()
        val role = people.roleIn(connection.person, connection.account)
        if (role?.grants(IdentityPermissions.AGENTS_CONNECT) != true) {
            connections.end(connection.account, connection.id, ConnectionEndReason.MEMBERSHIP_GONE)
            throw tokenInvalid()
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

    private fun take(connection: Connection) {
        val wait = limits.take(LimitRule.AGENT_REFRESHES, connection.id.toString()) ?: return
        meters
            .counter(LimitRule.REFUSED, LimitRule.RULE_TAG, LimitRule.AGENT_REFRESHES.tag)
            .increment()
        throw TryLater(PlatformErrors.REQUEST_TOO_MANY, wait)
    }

    private fun tokenInvalid() = Refused(IdentityErrors.OAUTH_TOKEN_INVALID)

    data class Command(
        val refresh: OAuthTokenValue,
        val clientId: String,
        val resource: String?,
    ) : PlatformCommand<IssuedTokens>
}
