package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.EventBench
import com.lumeserve.api.platform.testing.fixtures.module.PublishWidgetCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.util.AopTestUtils
import java.time.Clock
import java.time.Duration

@Import(EventTests::class)
class DeleteDeliveredEventsTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    gates: TestGates,
    private val bench: EventBench,
    job: DeleteDeliveredEvents,
) : UseCaseTest(dispatcher, clock) {
    private val delete = AopTestUtils.getUltimateTargetObject<DeleteDeliveredEvents>(job)
    private val person = aPerson()
    private val account = gates.anAccountWithListeners(person)

    @Test
    fun `delivered events are deleted 90 days after delivery`() {
        // given
        val old = deliveredAgo(Duration.ofDays(91))
        val recent = deliveredAgo(Duration.ofDays(89))

        // when
        delete.run()

        // then
        bench.rows.of(old.eventId).shouldBeEmpty()
        bench.rows.of(recent.eventId) shouldHaveSize 1
    }

    private fun deliveredAgo(ago: Duration): EventHeader {
        val header = send(PublishWidgetCommand(account, aWidgetName()), by = person)
        eventually { bench.statusOf(header) shouldBe "COMPLETED" }
        bench.rows.complete(
            bench.rowOf(header),
            clock.instant().minus(ago),
        )
        return header
    }
}
