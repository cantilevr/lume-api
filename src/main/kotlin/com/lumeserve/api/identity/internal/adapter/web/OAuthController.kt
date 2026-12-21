package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.command.ExchangeCode
import com.lumeserve.api.identity.internal.core.application.command.RefreshTokens
import com.lumeserve.api.identity.internal.core.application.command.RegisterClient
import com.lumeserve.api.identity.internal.core.application.command.RevokeToken
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.BackToClient
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.Started
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.ToConsole
import com.lumeserve.api.identity.internal.core.application.service.IssuedTokens
import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.CodeVerifier
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.limits.ClientAddress
import com.lumeserve.api.shared.InvalidValue
import io.swagger.v3.oas.annotations.Hidden
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.util.MultiValueMap
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.support.ServletUriComponentsBuilder
import java.net.URI

@Hidden
@RestController
class OAuthController(
    private val dispatcher: Dispatcher,
    private val issuer: OAuthIssuer,
) {
    @GetMapping("/oauth/authorize")
    fun authorize(
        @RequestParam params: MultiValueMap<String, String>,
    ): ResponseEntity<Unit> {
        val command =
            StartAuthorization.Command(
                clientId = params.getFirst(StartAuthorization.CLIENT_ID),
                redirectUri = params.getFirst(StartAuthorization.REDIRECT_URI),
                responseType = params.getFirst(StartAuthorization.RESPONSE_TYPE),
                codeChallenge = params.getFirst(StartAuthorization.CODE_CHALLENGE),
                codeChallengeMethod = params.getFirst(StartAuthorization.CODE_CHALLENGE_METHOD),
                state = params.getFirst(StartAuthorization.STATE),
                resource = params.getFirst(StartAuthorization.RESOURCE),
                duplicated = params.filterValues { it.size > 1 }.keys,
            )
        val to =
            when (val start = dispatcher.send(command)) {
                is Started -> {
                    "${issuer.connectUrl}?authorization=${start.authorization.value}"
                }

                is ToConsole -> {
                    "${issuer.connectUrl}?error=${start.code}"
                }

                is BackToClient -> {
                    start.redirectUri.withError(
                        start.error,
                        start.state,
                        issuer.issuer,
                    )
                }
            }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI(to)).build()
    }

    @PostMapping("/oauth/register", produces = [MediaType.APPLICATION_JSON_VALUE])
    @ResponseStatus(HttpStatus.CREATED)
    fun register(
        @RequestBody request: ClientRegistrationRequest,
        servletRequest: HttpServletRequest,
    ): ClientRegistrationResponse {
        val fields = Fields()
        val redirectUris =
            request.redirectUris.mapIndexed { index, uri ->
                fields.field("redirect_uris[$index]") { RedirectUri.of(uri) }
            }
        fields.field("redirect_uris") { OAuthClient.checkRedirectCount(request.redirectUris.size) }
        val name =
            request.clientName
                ?.takeIf { it.isNotBlank() }
                ?.let { fields.field("client_name") { ClientName.of(it) } }
        fields.field("token_endpoint_auth_method") {
            supported(
                request.tokenEndpointAuthMethod?.let(::listOf),
                listOf(ClientRegistrationResponse.AUTH_METHOD),
            )
        }
        fields.field("grant_types") {
            supported(request.grantTypes, ClientRegistrationResponse.GRANT_TYPES)
        }
        fields.field("response_types") {
            supported(request.responseTypes, ClientRegistrationResponse.RESPONSE_TYPES)
        }
        fields.orThrow()
        val client =
            dispatcher.send(
                RegisterClient.Command(
                    name,
                    redirectUris.map(::checkNotNull),
                    ClientAddress.of(servletRequest),
                ),
            )
        return ClientRegistrationResponse.of(client)
    }

    @PostMapping("/oauth/token", produces = [MediaType.APPLICATION_JSON_VALUE])
    fun token(
        @RequestParam params: MultiValueMap<String, String>,
        request: HttpServletRequest,
    ): TokenResponse {
        val sent = sentOnce(params, request)
        val issued =
            when (sent.required(GRANT_TYPE)) {
                AUTHORIZATION_CODE -> exchange(sent)
                REFRESH_TOKEN -> refresh(sent)
                else -> throw Refused(IdentityErrors.OAUTH_GRANT_TYPE_UNSUPPORTED)
            }
        return TokenResponse.of(issued)
    }

    @PostMapping("/oauth/revoke")
    fun revoke(
        @RequestParam params: MultiValueMap<String, String>,
        request: HttpServletRequest,
    ): ResponseEntity<Unit> {
        refuseQuery(request)
        val token = params.single(TOKEN)
        val clientId = params.single(CLIENT_ID)
        dispatcher.send(RevokeToken.Command(OAuthTokenValue.parse(token), clientId))
        return ResponseEntity.ok().build()
    }

    private fun exchange(sent: Map<String, String>): IssuedTokens {
        val code = sent.required(CODE)
        val clientId = sent.required(CLIENT_ID)
        val redirectUri = sent.required(REDIRECT_URI)
        val verifier = sent.required(CODE_VERIFIER)
        val command =
            ExchangeCode.Command(
                code = codeOf(code),
                clientId = clientId,
                redirectUri = redirectUri,
                verifier = CodeVerifier.of(verifier),
                resource = sent[RESOURCE],
            )
        return dispatcher.send(command)
    }

    private fun refresh(sent: Map<String, String>): IssuedTokens {
        val refresh = sent.required(REFRESH_TOKEN)
        val clientId = sent.required(CLIENT_ID)
        val command =
            RefreshTokens.Command(
                refresh = refreshOf(refresh),
                clientId = clientId,
                resource = sent[RESOURCE],
            )
        return dispatcher.send(command)
    }

    private fun sentOnce(
        params: MultiValueMap<String, String>,
        request: HttpServletRequest,
    ): Map<String, String> {
        refuseQuery(request)
        params.entries.firstOrNull { it.value.size > 1 }?.let { throw requestInvalid(it.key) }
        return params.toSingleValueMap().filterValues { it.isNotEmpty() }
    }

    private fun refuseQuery(request: HttpServletRequest) {
        ServletUriComponentsBuilder
            .fromRequest(request)
            .build()
            .queryParams
            .keys
            .firstOrNull()
            ?.let { throw requestInvalid(it) }
    }

    private fun MultiValueMap<String, String>.single(name: String): String =
        this[name]?.singleOrNull()?.takeIf { it.isNotEmpty() } ?: throw requestInvalid(name)

    private fun Map<String, String>.required(name: String): String =
        this[name] ?: throw requestInvalid(name)

    private fun codeOf(raw: String): Token =
        Token.parse(raw) ?: throw Refused(IdentityErrors.OAUTH_CODE_INVALID)

    private fun refreshOf(raw: String): OAuthTokenValue =
        OAuthTokenValue.parse(raw)?.takeIf { it.kind == OAuthTokenKind.REFRESH }
            ?: throw Refused(IdentityErrors.OAUTH_TOKEN_INVALID)

    private fun requestInvalid(parameter: String) =
        Refused(IdentityErrors.OAUTH_REQUEST_INVALID, mapOf(PARAMETER to parameter))

    private fun supported(
        sent: List<String>?,
        offered: List<String>,
    ) {
        if (!offered.containsAll(sent.orEmpty())) {
            throw InvalidValue(IdentityErrors.OAUTH_AUTH_METHOD_UNSUPPORTED)
        }
    }

    private companion object {
        const val GRANT_TYPE = "grant_type"
        const val AUTHORIZATION_CODE = "authorization_code"
        const val REFRESH_TOKEN = "refresh_token"
        const val TOKEN = "token"
        const val CODE = "code"
        const val CLIENT_ID = "client_id"
        const val REDIRECT_URI = "redirect_uri"
        const val CODE_VERIFIER = "code_verifier"
        const val RESOURCE = "resource"
        const val PARAMETER = "parameter"
    }
}
