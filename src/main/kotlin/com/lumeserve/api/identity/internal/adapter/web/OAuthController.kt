package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.command.RegisterClient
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
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Hidden
@RestController
class OAuthController(
    private val dispatcher: Dispatcher,
) {
    @PostMapping(
        "/oauth/register",
        consumes = [MediaType.APPLICATION_JSON_VALUE],
        produces = [MediaType.APPLICATION_JSON_VALUE],
    )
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
            supported(request.tokenEndpointAuthMethod?.let(::listOf), AUTH_METHODS)
        }
        fields.field("grant_types") { supported(request.grantTypes, GRANT_TYPES) }
        fields.field("response_types") { supported(request.responseTypes, RESPONSE_TYPES) }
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

    private companion object {
        val AUTH_METHODS = listOf(ClientRegistrationResponse.AUTH_METHOD)
        val GRANT_TYPES = ClientRegistrationResponse.GRANT_TYPES
        val RESPONSE_TYPES = ClientRegistrationResponse.RESPONSE_TYPES
    }
}
