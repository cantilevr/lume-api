package com.lumeserve.api.identity.internal.core.application.view

import com.lumeserve.api.identity.internal.core.application.port.ConnectionRow
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.shared.PersonId
import java.time.Instant

data class ConnectionView(
    val id: ConnectionId,
    val clientName: ClientName,
    val redirectHost: String,
    val person: PersonId,
    val personName: String,
    val connectedAt: Instant,
    val lastUsedAt: Instant,
) {
    companion object {
        fun from(row: ConnectionRow) =
            ConnectionView(
                row.connection.id,
                row.clientName,
                row.redirectHost,
                row.connection.person,
                row.personName.value,
                row.connection.createdAt,
                row.lastUsedAt,
            )
    }
}
