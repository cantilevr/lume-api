package com.lumeserve.api.identity.internal.adapter.web

import io.swagger.v3.oas.annotations.media.Schema

data class RequestSignInLinkRequest(
    @field:Schema(ref = "#/components/schemas/email")
    val email: String,
)
