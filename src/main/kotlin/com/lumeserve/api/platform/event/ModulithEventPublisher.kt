package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.command.LumeTransactionManager
import com.lumeserve.api.platform.command.TransactionAccount
import com.lumeserve.api.platform.security.CurrentCall
import io.micrometer.tracing.Tracer
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Clock

@Component
class ModulithEventPublisher(
    private val events: ApplicationEventPublisher,
    private val tracer: Tracer,
    private val clock: Clock,
) : EventPublisher {
    override fun header(): EventHeader {
        val call = CurrentCall.get()
        return EventHeader(
            eventId = EventId.new(clock),
            actor = call.causedBy ?: call.actor,
            occurredAt = call.occurredAt,
            accountId = (LumeTransactionManager.openAccount() as? TransactionAccount.In)?.account,
            commandId = call.commandId,
            traceparent = tracer.currentSpan()?.context()?.let(Traceparent::of),
        )
    }

    override fun publish(event: Event) {
        check(TransactionSynchronizationManager.isActualTransactionActive()) {
            "${event.javaClass.simpleName} was published outside a transaction, so no listener would get it"
        }
        events.publishEvent(event)
    }
}
