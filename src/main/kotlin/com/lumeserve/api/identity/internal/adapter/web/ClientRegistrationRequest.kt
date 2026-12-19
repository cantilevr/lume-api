package com.lumeserve.api.identity.internal.adapter.web

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy
import tools.jackson.databind.annotation.JsonDeserialize
import tools.jackson.databind.annotation.JsonNaming

@JsonNaming(SnakeCaseStrategy::class)
@JsonIgnoreProperties(ignoreUnknown = true)
data class ClientRegistrationRequest(
    @field:JsonDeserialize(using = StrictText::class)
    val clientName: String? = null,
    @field:JsonDeserialize(contentUsing = StrictText::class)
    val redirectUris: List<String> = emptyList(),
    @field:JsonDeserialize(using = StrictText::class)
    val tokenEndpointAuthMethod: String? = null,
    @field:JsonDeserialize(contentUsing = StrictText::class)
    val grantTypes: List<String>? = null,
    @field:JsonDeserialize(contentUsing = StrictText::class)
    val responseTypes: List<String>? = null,
)
