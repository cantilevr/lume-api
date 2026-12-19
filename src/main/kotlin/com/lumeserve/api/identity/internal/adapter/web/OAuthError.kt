package com.lumeserve.api.identity.internal.adapter.web

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonProperty

@JsonInclude(JsonInclude.Include.NON_NULL)
data class OAuthError(
    @get:JsonIgnore val status: Int,
    val error: String,
    @get:JsonProperty("error_description") val description: String? = null,
)
