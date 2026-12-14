package com.lumeserve.api.platform.event

import com.fasterxml.uuid.Generators
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.error.Unavailable
import com.lumeserve.api.platform.jobs.LoggedFailures
import com.lumeserve.api.platform.observability.LogContext
import com.lumeserve.api.platform.observability.LogField
import com.lumeserve.api.platform.observability.withField
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.SystemActor
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import io.micrometer.tracing.Tracer
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.slf4j.LoggerFactory
import org.slf4j.event.Level
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
class Listening(
    private val deliveries: EventDeliveries,
    private val meters: MeterRegistry,
    private val tracer: Tracer,
) {
    private val log = LoggerFactory.getLogger(Listening::class.java)

    @Around("@annotation(listener)")
    fun handle(
        call: ProceedingJoinPoint,
        listener: Listener,
    ): Any? {
        val event = call.args.single() as Event
        val span =
            tracer
                .spanBuilder()
                .apply {
                    Traceparent.parse(event.header.traceparent, tracer)?.let(::setParent)
                        ?: setNoParent()
                }.name(listener.name)
                .start()
        return try {
            tracer.withSpan(span).use {
                LogContext.with(
                    mapOf(
                        LogField.ACTOR to SystemActor,
                        LogField.LISTENER to listener.name,
                        LogField.CAUSED_BY to event.header.commandId,
                    ),
                ) { deliver(call, listener.name, event) }
            }
        } finally {
            span.end()
        }
    }

    private fun deliver(
        call: ProceedingJoinPoint,
        listener: String,
        event: Event,
    ): Any? {
        val delivery = Delivery(listener, event, deliveries.attempt(listener, event.header.eventId))
        val sample = Timer.start(meters)
        try {
            runCatching { refusalFrom(call, listener, event.header) }
                .onSuccess { refusal ->
                    delivery.outcome = if (refusal == null) HANDLED else SKIPPED
                    delivery.write(levelFor(refusal, delivery.attempt), refusal)
                }.onFailure { failed(delivery, it) }
                .getOrThrow()
        } finally {
            sample.stop(
                Timer
                    .builder("lume.event.delivery")
                    .tag("listener", listener)
                    .tag("event", event.javaClass.simpleName)
                    .tag("outcome", delivery.outcome)
                    .register(meters),
            )
        }
        return null
    }

    private fun refusalFrom(
        call: ProceedingJoinPoint,
        listener: String,
        header: EventHeader,
    ): Refusal? =
        try {
            callAs(call, listener, header)
            null
        } catch (refusal: Refusal) {
            if (isRetried(refusal)) throw refusal
            refusal
        }

    private fun failed(
        delivery: Delivery,
        failure: Throwable,
    ) {
        tracer.currentSpan()?.error(failure)
        LoggedFailures.remember(failure)
        delivery.write(
            if (delivery.attempt == EventDeliveries.STUCK_AFTER) Level.ERROR else Level.WARN,
            failure = failure,
        )
    }

    private fun callAs(
        call: ProceedingJoinPoint,
        listener: String,
        header: EventHeader,
    ) {
        CurrentCall(
            actor = SystemActor,
            commandId = commandIdFor(header.eventId, listener),
            occurredAt = header.occurredAt,
            causedBy = header.actor,
            causedByCommand = header.commandId,
        ).around { call.proceed() }
    }

    private fun isRetried(refusal: Refusal): Boolean =
        refusal is TryLater ||
            refusal is Unavailable ||
            (refusal is Conflict && refusal.code.key == PlatformErrors.COMMAND_IN_PROGRESS)

    private fun levelFor(
        refusal: Refusal?,
        attempt: Int,
    ): Level =
        if (refusal != null && attempt == 1 && refusal.code.key !in QUIET_ON_FIRST_ATTEMPT) {
            Level.WARN
        } else {
            Level.INFO
        }

    private inner class Delivery(
        val listener: String,
        val event: Event,
        val attempt: Int,
    ) {
        private val started = System.nanoTime()
        var outcome = FAILED

        fun write(
            level: Level,
            refusal: Refusal? = null,
            failure: Throwable? = null,
        ) {
            log
                .atLevel(level)
                .setCause(failure)
                .addKeyValue("event", event.javaClass.simpleName)
                .addKeyValue("outcome", outcome)
                .addKeyValue("attempt", attempt)
                .withField("code", refusal?.code?.key)
                .addKeyValue("duration_ms", (System.nanoTime() - started) / NANOS_PER_MILLI)
                .log("{} {} by {}", event.javaClass.simpleName, outcome, listener)
        }
    }

    companion object {
        private const val HANDLED = "handled"
        private const val SKIPPED = "skipped"
        private const val FAILED = "failed"
        private const val NANOS_PER_MILLI = 1_000_000L
        private val QUIET_ON_FIRST_ATTEMPT =
            setOf(
                PlatformErrors.COMMAND_ALREADY_DONE,
                PlatformErrors.COMMAND_ID_REUSED,
                PlatformErrors.PRODUCT_OFF,
            )

        fun commandIdFor(
            event: EventId,
            listener: String,
        ): CommandId = CommandId(Generators.nameBasedGenerator(event.value).generate(listener))
    }
}
