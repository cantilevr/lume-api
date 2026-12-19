package com.lumeserve.api.identity.internal.core.domain

import java.time.Instant

data class ClientDocument(
    val redirectUris: List<RedirectUri>,
    val fetchedAt: Instant,
)
