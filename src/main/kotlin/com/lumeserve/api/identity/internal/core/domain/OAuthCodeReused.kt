package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.shared.AccountId

class OAuthCodeReused(
    val account: AccountId,
    val connection: ConnectionId,
) : RuntimeException("$connection's code was redeemed again")
