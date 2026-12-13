package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.security.SessionId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class SignOut(
    private val store: SessionStore,
) : CommandUseCase<SignOut.Command, Unit> {
    override val permission = IdentityPermissions.SESSIONS_END

    override fun execute(input: Command) = store.signOut(input.session)

    data class Command(
        val session: SessionId,
    ) : PlatformCommand<Unit>
}
