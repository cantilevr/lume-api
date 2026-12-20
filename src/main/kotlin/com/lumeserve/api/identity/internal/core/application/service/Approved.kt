package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.Token

class Approved(
    val connection: Connection,
    val code: Token,
    val authorization: Authorization,
)
