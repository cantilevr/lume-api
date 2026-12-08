package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.EventBench
import com.lumeserve.api.platform.testing.fixtures.Spans
import com.lumeserve.api.platform.testing.fixtures.module.PublishWidgetCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.WidgetListener
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.micrometer.tracing.Tracer
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock

@Import(EventTests::class)
class EventTracingTest(
    dispatcher: Dispatcher,
    clock: Clock,
    gates: TestGates,
    private val bench: EventBench,
    private val spans: Spans,
    private val tracer: Tracer,
) : UseCaseTest(dispatcher, clock) {
    private val person = aPerson()
    private val account = gates.anAccountWithListeners(person)

    @Test
    fun `the listener continues the publisher's trace`() {
        // given
        val name = aWidgetName()
        val span = tracer.nextSpan().name("test").start()

        // when
        val header =
            tracer.withSpan(span).use { send(PublishWidgetCommand(account, name), by = person) }
        span.end()

        // then
        eventually { bench.hearings.heard[name].shouldNotBeNull() }
        val traceId = span.context().traceId()
        bench.hearings.heard
            .getValue(name)
            .span
            ?.traceId() shouldBe traceId
        eventually {
            val listening = spans.inTrace(traceId).single { it.name == WidgetListener.NAME }
            listening.parentSpanId shouldBe checkNotNull(header.traceparent).split("-")[2]
        }
    }
}
