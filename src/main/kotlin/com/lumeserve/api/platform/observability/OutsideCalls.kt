package com.lumeserve.api.platform.observability

import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.Duration

@Component
class OutsideCalls(
    private val meters: MeterRegistry,
) {
    private val log = LoggerFactory.getLogger(OutsideCalls::class.java)

    fun record(call: OutsideCall) {
        Timer
            .builder(NAME)
            .tag("service", call.service)
            .tag("operation", call.operation)
            .tag("outcome", call.outcome.key)
            .register(meters)
            .record(call.duration)
        val line =
            when (call.outcome) {
                Outcome.DONE -> log.atInfo()
                Outcome.FAILED -> log.atWarn()
            }
        line
            .addKeyValue("service", call.service)
            .addKeyValue("operation", call.operation)
            .addKeyValue("outcome", call.outcome.key)
            .withField("status", call.status)
            .addKeyValue("duration_ms", call.duration.toMillis())
            .withField("external_id", call.externalId)
            .log("Called {} {}", call.service, call.operation)
    }

    enum class Outcome(
        val key: String,
    ) {
        DONE("done"),
        FAILED("failed"),
    }

    companion object {
        const val NAME = "lume.outside.call"
    }
}

data class OutsideCall(
    val service: String,
    val operation: String,
    val outcome: OutsideCalls.Outcome,
    val status: Int?,
    val duration: Duration,
    val externalId: String? = null,
)
