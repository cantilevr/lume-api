package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.AuthorizationStore
import com.lumeserve.api.platform.command.CommandUseCase
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class DeleteDeadOAuthData(
    private val store: AuthorizationStore,
) : CommandUseCase<DeleteDeadOAuthData.Command, Int> {
    override val permission = IdentityPermissions.OAUTH_DATA_DELETE_DEAD

    override fun execute(input: Command) = store.deleteDead()

    data object Command : PlatformCommand<Int>
}
