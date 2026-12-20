package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue

data class TestAgent(
    val connection: Connection,
    val client: OAuthClient,
    val access: OAuthTokenValue,
    val refresh: OAuthTokenValue,
)
