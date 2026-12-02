package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.shared.AccountId
import java.time.Instant

data class EventHeader(
    val eventId: EventId,
    val actor: Actor,
    val occurredAt: Instant,
    val accountId: AccountId?,
    val commandId: CommandId?,
    val traceparent: String?,
)

interface Event {
    val header: EventHeader
}

abstract class AccountEvent(
    header: EventHeader,
) : Event {
    abstract override val header: EventHeader

    init {
        checkNotNull(header.accountId) {
            "${javaClass.simpleName} happens in an account, but its header has none"
        }
        checkNotNull(header.commandId) { "${javaClass.simpleName} has no command in its header" }
    }
}
