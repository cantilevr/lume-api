package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.platform.command.CommandUseCase
import org.springframework.stereotype.Component

@Component
class DeleteEndedSessions(
    private val store: SessionStore,
) : CommandUseCase<DeleteEndedSessions.Command, Int> {
    override val permission = IdentityPermissions.SESSIONS_DELETE_ENDED

    override fun execute(input: Command) = store.deleteEnded()

    data object Command : com.lumeserve.api.platform.command.Command<Int>
}
