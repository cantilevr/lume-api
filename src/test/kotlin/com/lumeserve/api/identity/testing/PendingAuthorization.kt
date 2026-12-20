package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.CodeVerifier

data class PendingAuthorization(
    val authorization: Authorization,
    val verifier: CodeVerifier,
)
