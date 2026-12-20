package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.AuthorizationStore
import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.platform.command.CommandUseCase
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class DenyAuthorization(
    private val store: AuthorizationStore,
    private val issuer: OAuthIssuer,
) : CommandUseCase<DenyAuthorization.Command, String> {
    override val permission = IdentityPermissions.AUTHORIZATIONS_DENY

    override fun execute(input: Command): String {
        val request = store.deny(input.authorization).request
        val params =
            buildMap {
                put("error", ACCESS_DENIED)
                request.state?.let { put("state", it) }
                put("iss", issuer.issuer)
            }
        return request.redirectUri.withQuery(params)
    }

    data class Command(
        val authorization: AuthorizationId,
    ) : PlatformCommand<String>

    companion object {
        private const val ACCESS_DENIED = "access_denied"
    }
}
