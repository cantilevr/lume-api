package com.lumeserve.api.identity.internal.adapter.web

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy
import tools.jackson.databind.annotation.JsonNaming

@JsonNaming(SnakeCaseStrategy::class)
data class AuthorizationServerMetadata(
    val issuer: String,
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val registrationEndpoint: String,
    val revocationEndpoint: String,
    val responseTypesSupported: List<String>,
    val grantTypesSupported: List<String>,
    val codeChallengeMethodsSupported: List<String>,
    val tokenEndpointAuthMethodsSupported: List<String>,
    val revocationEndpointAuthMethodsSupported: List<String>,
    val clientIdMetadataDocumentSupported: Boolean,
    val authorizationResponseIssParameterSupported: Boolean,
) {
    companion object {
        fun of(issuer: OAuthIssuer): AuthorizationServerMetadata =
            AuthorizationServerMetadata(
                issuer = issuer.issuer,
                authorizationEndpoint = "${issuer.issuer}/oauth/authorize",
                tokenEndpoint = "${issuer.issuer}/oauth/token",
                registrationEndpoint = "${issuer.issuer}/oauth/register",
                revocationEndpoint = "${issuer.issuer}/oauth/revoke",
                responseTypesSupported = listOf("code"),
                grantTypesSupported = listOf("authorization_code", "refresh_token"),
                codeChallengeMethodsSupported = listOf("S256"),
                tokenEndpointAuthMethodsSupported = listOf("none"),
                revocationEndpointAuthMethodsSupported = listOf("none"),
                clientIdMetadataDocumentSupported = true,
                authorizationResponseIssParameterSupported = true,
            )
    }
}
