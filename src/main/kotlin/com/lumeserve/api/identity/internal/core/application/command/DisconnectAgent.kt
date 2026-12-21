package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.ConnectionStore
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class DisconnectAgent(
    private val connections: ConnectionStore,
) : CommandUseCase<DisconnectAgent.Command, Unit> {
    override val permission = IdentityPermissions.AGENTS_DISCONNECT

    override fun execute(input: Command) {
        if (!connections.end(input.account, input.connection, ConnectionEndReason.DISCONNECTED)) {
            throw NotFound(IdentityErrors.AGENT_NOT_FOUND)
        }
    }

    data class Command(
        override val account: AccountId,
        val connection: ConnectionId,
    ) : PlatformCommand<Unit>,
        ForAccount
}
