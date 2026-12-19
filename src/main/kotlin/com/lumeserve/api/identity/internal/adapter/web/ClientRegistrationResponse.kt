package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy
import tools.jackson.databind.annotation.JsonNaming

@JsonNaming(SnakeCaseStrategy::class)
data class ClientRegistrationResponse(
    val clientId: String,
    val clientIdIssuedAt: Long,
    val clientName: String,
    val redirectUris: List<String>,
    val tokenEndpointAuthMethod: String,
    val grantTypes: List<String>,
    val responseTypes: List<String>,
) {
    companion object {
        const val AUTH_METHOD = "none"
        val GRANT_TYPES = listOf("authorization_code", "refresh_token")
        val RESPONSE_TYPES = listOf("code")

        fun of(client: OAuthClient) =
            ClientRegistrationResponse(
                clientId = client.clientId.value,
                clientIdIssuedAt = client.createdAt.epochSecond,
                clientName = client.name.value,
                redirectUris = client.redirectUris.map { it.value },
                tokenEndpointAuthMethod = AUTH_METHOD,
                grantTypes = GRANT_TYPES,
                responseTypes = RESPONSE_TYPES,
            )
    }
}
