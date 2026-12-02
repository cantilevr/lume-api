package com.lumeserve.api.platform.event

import io.micrometer.tracing.TraceContext
import io.micrometer.tracing.Tracer

object Traceparent {
    private val format = Regex("00-([0-9a-f]{32})-([0-9a-f]{16})-([0-9a-f]{2})")

    fun of(context: TraceContext): String =
        "00-${context.traceId()}-${context.spanId()}-${if (context.sampled() == false) "00" else "01"}"

    fun parse(
        traceparent: String?,
        tracer: Tracer,
    ): TraceContext? {
        val (traceId, spanId, flags) =
            traceparent?.let(format::matchEntire)?.destructured
                ?: return null
        return tracer
            .traceContextBuilder()
            .traceId(traceId)
            .spanId(spanId)
            .sampled(flags == "01")
            .build()
    }
}
