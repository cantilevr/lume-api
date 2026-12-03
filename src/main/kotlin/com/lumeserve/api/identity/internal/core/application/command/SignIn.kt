package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.platform.command.CommandUseCase
import org.springframework.stereotype.Component
import java.time.Instant

@Component
class SignIn(
    private val store: SessionStore,
) : CommandUseCase<SignIn.Command, SignIn.OpenedSession> {
    override val permission = IdentityPermissions.SESSIONS_OPEN

    override fun execute(input: Command): OpenedSession {
        val opened = store.signIn(input.token, input.userAgent)
        return OpenedSession(opened.token, opened.expiresAt)
    }

    data class Command(
        val token: Token,
        val userAgent: String,
    ) : com.lumeserve.api.platform.command.Command<OpenedSession>

    data class OpenedSession(
        val token: Token,
        val expiresAt: Instant,
    )
}
