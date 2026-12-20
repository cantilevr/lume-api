package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.AuthorizationStore
import com.lumeserve.api.identity.internal.core.application.service.ClientResolver
import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import com.lumeserve.api.identity.internal.core.application.service.ResolvedClient
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.AuthorizationRequest
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.CodeChallenge
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.shared.InvalidValue
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class StartAuthorization(
    private val resolver: ClientResolver,
    private val store: AuthorizationStore,
    private val issuer: OAuthIssuer,
) : CommandUseCase<StartAuthorization.Command, StartAuthorization.AuthorizationStart> {
    override val permission = IdentityPermissions.AUTHORIZATIONS_START

    override fun execute(input: Command): AuthorizationStart {
        val resolved =
            try {
                resolver.resolve(ClientIdentifier.parse(input.sent(CLIENT_ID, input.clientId)))
            } catch (unknown: InvalidValue) {
                return ToConsole(unknown.code)
            } catch (refused: Refused) {
                return ToConsole(refused.code.key)
            }
        val redirectUri =
            redirectUriOf(input, resolved)
                ?: return ToConsole(IdentityErrors.OAUTH_REDIRECT_INVALID)
        val state = input.sent(STATE, input.state)
        val challenge = challengeOf(input)
        val error = errorOf(input, challenge, state)
        if (error != null || challenge == null) {
            return BackToClient(redirectUri, error ?: INVALID_REQUEST, state)
        }
        return Started(store.start(resolved, redirectUri, challenge, state).id)
    }

    private fun challengeOf(input: Command): CodeChallenge? =
        try {
            CodeChallenge.of(input.sent(CODE_CHALLENGE, input.codeChallenge))
        } catch (_: InvalidValue) {
            null
        }

    private fun errorOf(
        input: Command,
        challenge: CodeChallenge?,
        state: String?,
    ): String? =
        when {
            input.sent(RESPONSE_TYPE, input.responseType) != CODE -> UNSUPPORTED_RESPONSE_TYPE
            challenge == null -> INVALID_REQUEST
            input.sent(CODE_CHALLENGE_METHOD, input.codeChallengeMethod) != S256 -> INVALID_REQUEST
            STATE in input.duplicated -> INVALID_REQUEST
            (state?.length ?: 0) > AuthorizationRequest.STATE_MAX -> INVALID_REQUEST
            RESOURCE in input.duplicated -> INVALID_TARGET
            input.resource != null && input.resource != issuer.resource -> INVALID_TARGET
            else -> null
        }

    private fun redirectUriOf(
        input: Command,
        resolved: ResolvedClient,
    ): RedirectUri? {
        val redirectUri =
            try {
                RedirectUri.of(input.sent(REDIRECT_URI, input.redirectUri))
            } catch (_: InvalidValue) {
                return null
            }
        return redirectUri.takeIf(resolved.client::accepts)
    }

    data class Command(
        val clientId: String?,
        val redirectUri: String?,
        val responseType: String?,
        val codeChallenge: String?,
        val codeChallengeMethod: String?,
        val state: String?,
        val resource: String?,
        val duplicated: Set<String> = emptySet(),
    ) : PlatformCommand<AuthorizationStart> {
        fun sent(
            name: String,
            value: String?,
        ): String? = value.takeUnless { name in duplicated }
    }

    sealed interface AuthorizationStart

    data class Started(
        val authorization: AuthorizationId,
    ) : AuthorizationStart

    data class ToConsole(
        val code: String,
    ) : AuthorizationStart

    data class BackToClient(
        val redirectUri: RedirectUri,
        val error: String,
        val state: String?,
    ) : AuthorizationStart

    companion object {
        const val CLIENT_ID = "client_id"
        const val REDIRECT_URI = "redirect_uri"
        const val RESPONSE_TYPE = "response_type"
        const val CODE_CHALLENGE = "code_challenge"
        const val CODE_CHALLENGE_METHOD = "code_challenge_method"
        const val STATE = "state"
        const val RESOURCE = "resource"

        const val UNSUPPORTED_RESPONSE_TYPE = "unsupported_response_type"
        const val INVALID_REQUEST = "invalid_request"
        const val INVALID_TARGET = "invalid_target"

        private const val CODE = "code"
        private const val S256 = "S256"
    }
}
