package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.view.ConnectionView
import java.time.Instant

data class AgentResponse(
    val id: String,
    val clientName: String,
    val redirectHost: String,
    val personId: String,
    val personName: String,
    val connectedAt: Instant,
    val lastUsedAt: Instant,
) {
    companion object {
        fun of(view: ConnectionView) =
            AgentResponse(
                view.id.value.toString(),
                view.clientName.value,
                view.redirectHost,
                view.person.value.toString(),
                view.personName,
                view.connectedAt,
                view.lastUsedAt,
            )
    }
}
