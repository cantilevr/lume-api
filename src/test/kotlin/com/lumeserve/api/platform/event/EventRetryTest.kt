package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.EventBench
import com.lumeserve.api.platform.testing.fixtures.LogLines
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.module.PublishWidgetCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.text
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
import org.springframework.test.util.AopTestUtils
import java.time.Duration

@ExtendWith(OutputCaptureExtension::class)
@Import(EventTests::class)
@Isolated
class EventRetryTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    gates: TestGates,
    private val bench: EventBench,
    job: EventRetryJob,
) : UseCaseTest(dispatcher, clock) {
    private val retry = AopTestUtils.getUltimateTargetObject<EventRetryJob>(job)
    private val person = aPerson()
    private val account = gates.anAccountWithListeners(person)

    @Test
    fun `a failed delivery is retried by the job once a minute has passed`() {
        // given
        val name = aWidgetName()
        val header = failedOnce(name)

        // when
        retry.run()
        val tooSoon = bench.statusOf(header)
        clock.advance(Duration.ofMinutes(1))
        retry.run()

        // then
        tooSoon shouldBe "FAILED"
        eventually { bench.statusOf(header) shouldBe "COMPLETED" }
        bench.hearings.heard[name].shouldNotBeNull()
        bench.hearings.deliveriesOf(name) shouldBe 2
    }

    @Test
    fun `after a second failure the job waits 2 minutes`() {
        // given
        val name = aWidgetName()
        val header = failedOnce(name, times = 2)
        clock.advance(Duration.ofMinutes(1))
        retry.run()
        eventually { bench.hearings.deliveriesOf(name) shouldBe 2 }
        eventually { bench.statusOf(header) shouldBe "FAILED" }

        // when
        clock.advance(Duration.ofMinutes(1))
        retry.run()
        val afterOneMinute = bench.statusOf(header)
        clock.advance(Duration.ofMinutes(1))
        retry.run()

        // then
        afterOneMinute shouldBe "FAILED"
        eventually { bench.statusOf(header) shouldBe "COMPLETED" }
        bench.hearings.deliveriesOf(name) shouldBe 3
    }

    @Test
    fun `each retry waits twice as long as the one before, up to an hour`() {
        // when
        val waits = (1..8).map { EventRetryJob.waitAfter(failures = it).toMinutes() }

        // then
        waits shouldBe listOf(1L, 2L, 4L, 8L, 16L, 32L, 60L, 60L)
    }

    @Test
    fun `the 10th failed delivery is an error, the ones before it warnings`(
        output: CapturedOutput,
    ) {
        // given
        val header = failedOnce(aWidgetName(), times = 2)
        val row =
            bench.rowOf(header)
        bench.rows.fail(row, attempts = 9, lastTriedAt = clock.instant())
        clock.advance(Duration.ofHours(1))

        // when
        retry.run()

        // then
        eventually {
            val lines =
                LogLines.from(output, Listening::class.java.name).filter { it.isFor(header) }
            lines.map { it.text("attempt") to it.text("level") } shouldBe
                listOf("1" to "WARN", "10" to "ERROR")
        }
    }

    private fun failedOnce(
        name: String,
        times: Int = 1,
    ): EventHeader {
        bench.hearings.failNext(name, times)
        val header = send(PublishWidgetCommand(account, name), by = person)
        eventually { bench.statusOf(header) shouldBe "FAILED" }
        return header
    }
}
