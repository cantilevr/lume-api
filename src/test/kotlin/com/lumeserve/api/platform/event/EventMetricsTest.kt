package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.EventBench
import com.lumeserve.api.platform.testing.fixtures.module.PublishWidgetCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.WidgetListener
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Clock

@Import(EventTests::class)
@Isolated
class EventMetricsTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    gates: TestGates,
    private val bench: EventBench,
    private val metrics: EventMetrics,
    private val meters: MeterRegistry,
) : UseCaseTest(dispatcher, clock) {
    private val person = aPerson()
    private val account = gates.anAccountWithListeners(person)

    @Test
    fun `each delivery is timed by its listener, event and outcome`() {
        // given
        val handled = timed("handled")
        val failed = timed("failed")
        val good = aWidgetName()
        val bad = aWidgetName()
        bench.hearings.failNext(bad)

        // when
        send(PublishWidgetCommand(account, good), by = person)
        send(PublishWidgetCommand(account, bad), by = person)

        // then
        eventually {
            timed("handled") shouldBeGreaterThan handled
            timed("failed") shouldBeGreaterThan failed
        }
    }

    @Test
    fun `lume event stuck counts the listener's events that failed 10 times or more`() {
        // given
        val stuck = failedOnce()
        val failing = failedOnce()
        val before = metrics.stuck(WidgetListener.NAME)

        // when
        bench.rows.fail(bench.rowOf(stuck), attempts = 10, lastTriedAt = clock.instant())
        bench.rows.fail(bench.rowOf(failing), attempts = 9, lastTriedAt = clock.instant())

        // then
        metrics.stuck(WidgetListener.NAME) shouldBe before + 1
    }

    @Test
    fun `lume event stuck is registered for every listener`() {
        // when
        val gauge = meters.find("lume.event.stuck").tag("listener", WidgetListener.NAME).gauge()

        // then
        gauge?.value() shouldBe metrics.stuck(WidgetListener.NAME)
    }

    private fun failedOnce(): EventHeader {
        val name = aWidgetName()
        bench.hearings.failNext(name)
        val header = send(PublishWidgetCommand(account, name), by = person)
        eventually { bench.statusOf(header) shouldBe "FAILED" }
        return header
    }

    private fun timed(outcome: String): Long =
        meters
            .find("lume.event.delivery")
            .tags("listener", WidgetListener.NAME, "event", "WidgetAdded", "outcome", outcome)
            .timer()
            ?.count() ?: 0
}
