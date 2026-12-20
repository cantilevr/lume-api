package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.command.RegisterClient
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.BackToClient
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.Started
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.ToConsole
import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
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

    private fun supported(
        sent: List<String>?,
        offered: List<String>,
    ) {
        if (!offered.containsAll(sent.orEmpty())) {
            throw InvalidValue(IdentityErrors.OAUTH_AUTH_METHOD_UNSUPPORTED)
        }
    }
}
