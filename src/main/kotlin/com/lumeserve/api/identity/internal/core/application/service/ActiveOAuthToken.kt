package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthToken

class ActiveOAuthToken(
    val token: OAuthToken,
    val connection: Connection,
    val client: OAuthClient,
)
