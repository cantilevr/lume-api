package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.PersonStore
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.shared.Email
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class RequestSignInLink(
    private val store: PersonStore,
) : CommandUseCase<RequestSignInLink.Command, Unit> {
    override val permission = IdentityPermissions.SIGN_IN_LINKS_REQUEST

    override fun execute(input: Command) = store.requestSignInLink(input.email)

    data class Command(
        val email: Email,
    ) : PlatformCommand<Unit>
}
