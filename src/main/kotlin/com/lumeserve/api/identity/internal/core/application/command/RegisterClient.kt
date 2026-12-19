package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.OAuthClientStore
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.limits.LimitRule
import com.lumeserve.api.platform.limits.RateLimits
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class RegisterClient(
    private val store: OAuthClientStore,
    private val limits: RateLimits,
    private val meters: MeterRegistry,
) : CommandUseCase<RegisterClient.Command, OAuthClient> {
    override val permission = IdentityPermissions.OAUTH_CLIENTS_REGISTER

    override fun execute(input: Command): OAuthClient {
        input.caller?.let(::take)
        return store.register(input.name, input.redirectUris)
    }

    private fun take(caller: String) {
        val wait = limits.take(LimitRule.CLIENT_REGISTRATIONS, caller) ?: return
        meters.counter(REFUSED, "rule", LimitRule.CLIENT_REGISTRATIONS.tag).increment()
        throw TryLater(PlatformErrors.REQUEST_TOO_MANY, wait)
    }

    data class Command(
        val name: ClientName?,
        val redirectUris: List<RedirectUri>,
        val caller: String?,
    ) : PlatformCommand<OAuthClient>

    private companion object {
        const val REFUSED = "lume.limit.refused"
    }
}
