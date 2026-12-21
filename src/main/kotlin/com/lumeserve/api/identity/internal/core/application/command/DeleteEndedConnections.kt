package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.ConnectionStore
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class DeleteEndedConnections(
    private val store: ConnectionStore,
) : CommandUseCase<DeleteEndedConnections.Command, Int> {
    override val permission = IdentityPermissions.CONNECTIONS_DELETE_ENDED

    override fun execute(input: Command) = store.deleteInactive(input.account)

    data class Command(
        override val account: AccountId,
    ) : PlatformCommand<Int>,
        ForAccount
}
