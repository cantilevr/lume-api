package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.service.OAuthIssuer
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy
import tools.jackson.databind.annotation.JsonNaming

@JsonNaming(SnakeCaseStrategy::class)
data class ProtectedResourceMetadata(
    val resource: String,
    val authorizationServers: List<String>,
    val bearerMethodsSupported: List<String>,
    val resourceName: String,
) {
    companion object {
        fun of(issuer: OAuthIssuer): ProtectedResourceMetadata =
            ProtectedResourceMetadata(
                resource = issuer.resource,
                authorizationServers = listOf(issuer.issuer),
                bearerMethodsSupported = listOf("header"),
                resourceName = "lume",
            )
    }
}
