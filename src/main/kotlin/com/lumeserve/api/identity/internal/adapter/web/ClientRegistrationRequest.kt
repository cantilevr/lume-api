package com.lumeserve.api.identity.internal.adapter.web

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy
import tools.jackson.databind.annotation.JsonNaming

@JsonNaming(SnakeCaseStrategy::class)
@JsonIgnoreProperties(ignoreUnknown = true)
data class ClientRegistrationRequest(
    val clientName: String? = null,
    val redirectUris: List<String> = emptyList(),
    val tokenEndpointAuthMethod: String? = null,
    val grantTypes: List<String>? = null,
    val responseTypes: List<String>? = null,
)
