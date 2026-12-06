package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.LinkStore
import com.lumeserve.api.platform.command.CommandUseCase
import org.springframework.stereotype.Component

@Component
class DeleteDeadLinks(
    private val store: LinkStore,
) : CommandUseCase<DeleteDeadLinks.Command, Int> {
    override val permission = IdentityPermissions.LINKS_DELETE_DEAD

    override fun execute(input: Command) = store.deleteDead()

    data object Command : com.lumeserve.api.platform.command.Command<Int>
}
