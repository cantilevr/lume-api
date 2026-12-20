package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.domain.OAuthClient

data class ResolvedClient(
    val client: OAuthClient,
    val fetched: Boolean,
)
