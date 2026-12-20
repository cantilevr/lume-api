package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.AuthorizationStore
import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class AllowAuthorization(
    private val store: AuthorizationStore,
    private val issuer: OAuthIssuer,
) : CommandUseCase<AllowAuthorization.Command, AllowAuthorization.AllowedAuthorization> {
    override val permission = IdentityPermissions.AGENTS_CONNECT

    override fun execute(input: Command): AllowedAuthorization {
        val approved = store.approve(input.account, input.authorization, input.person)
        val request = approved.authorization.request
        val redirectTo =
            request.redirectUri.withQuery(
                buildMap {
                    put(CODE, approved.code.value)
                    request.state?.let { put(STATE, it) }
                    put(ISS, issuer.issuer)
                },
            )
        return AllowedAuthorization(approved.connection.id, redirectTo)
    }

    data class Command(
        override val account: AccountId,
        val authorization: AuthorizationId,
        val person: PersonId,
    ) : PlatformCommand<AllowedAuthorization>,
        ForAccount

    data class AllowedAuthorization(
        val connection: ConnectionId,
        val redirectTo: String,
    )

    private companion object {
        const val CODE = "code"
        const val STATE = "state"
        const val ISS = "iss"
    }
}
