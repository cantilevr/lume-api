package com.lumeserve.api.identity.internal.adapter.web

import io.swagger.v3.oas.annotations.media.Schema
import java.util.UUID

data class RequestSignInLinkRequest(
    @field:Schema(ref = "#/components/schemas/email")
    val email: String,
    val authorization: UUID? = null,
)
