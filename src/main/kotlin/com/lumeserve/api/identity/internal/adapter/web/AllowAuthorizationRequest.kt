package com.lumeserve.api.identity.internal.adapter.web

import java.util.UUID

data class AllowAuthorizationRequest(
    val authorization: UUID,
)
