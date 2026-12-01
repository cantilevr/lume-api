package com.lumeserve.api.platform.testing.fixtures

import io.opentelemetry.sdk.common.CompletableResultCode
import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.data.SpanData
import io.opentelemetry.sdk.trace.export.SpanExporter
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.test.context.TestComponent
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

@TestComponent
class Spans(
    private val provider: ObjectProvider<SdkTracerProvider>,
) : SpanExporter {
    private val exported = CopyOnWriteArrayList<SpanData>()

    fun count(): Int = flushed().size

    fun since(count: Int): List<SpanData> = flushed().drop(count)

    fun inTrace(traceId: String): List<SpanData> = flushed().filter { it.traceId == traceId }

    private fun flushed(): List<SpanData> {
        provider.getObject().forceFlush().join(WAIT_SECONDS, TimeUnit.SECONDS)
        return exported.toList()
    }

    override fun export(spans: Collection<SpanData>): CompletableResultCode {
        exported += spans
        return CompletableResultCode.ofSuccess()
    }

    override fun flush(): CompletableResultCode = CompletableResultCode.ofSuccess()

    override fun shutdown(): CompletableResultCode = CompletableResultCode.ofSuccess()

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
