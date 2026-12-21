package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.PersonName
import java.time.Instant

data class ConnectionRow(
    val connection: Connection,
    val clientName: ClientName,
    val redirectHost: String,
    val personName: PersonName,
    val lastUsedAt: Instant,
)
