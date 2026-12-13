package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.security.SessionId
import org.springframework.stereotype.Component
import java.time.Instant
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class SignIn(
    private val store: SessionStore,
) : CommandUseCase<SignIn.Command, SignIn.OpenedSession> {
    override val permission = IdentityPermissions.SESSIONS_OPEN

    override fun execute(input: Command): OpenedSession {
        val opened = store.signIn(input.token, input.userAgent, input.replacing)
        return OpenedSession(opened.token, opened.expiresAt)
    }

    data class Command(
        val token: Token,
        val userAgent: String,
        val replacing: SessionId? = null,
    ) : PlatformCommand<OpenedSession>

    data class OpenedSession(
        val token: Token,
        val expiresAt: Instant,
    )
}
