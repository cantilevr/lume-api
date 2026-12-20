package com.lumeserve.api.identity.internal.core.application.port

data class ClientMetadata(
    val clientId: String,
    val clientName: String?,
    val redirectUris: List<String>,
    val tokenEndpointAuthMethod: String?,
)
