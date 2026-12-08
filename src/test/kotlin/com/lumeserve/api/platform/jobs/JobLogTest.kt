package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.LogLines
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.TestJobs
import com.lumeserve.api.platform.testing.fixtures.text
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.micrometer.tracing.Tracer
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
import org.springframework.scheduling.TaskScheduler
import java.time.Clock
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

@Import(TestGates::class, TestJobs::class)
@ExtendWith(OutputCaptureExtension::class)
@Isolated
class JobLogTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val testJobs: TestJobs,
    private val scheduler: TaskScheduler,
    private val tracer: Tracer,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `each run writes one line with its outcome and count, in a trace of its own`(
        output: CapturedOutput,
    ) {
        // when
        testJobs.counts()
        testJobs.counts()

        // then
        val lines = jobLines(output, TestJobs.COUNTS)
        lines shouldHaveSize 2
        lines.forEach {
            it.text("level") shouldBe "INFO"
            it.text("outcome") shouldBe "done"
            it["count"].asInt() shouldBe TestJobs.COUNTED
            it.text("actor") shouldBe "system"
            it.has("duration_ms") shouldBe true
        }
        lines[0].text("trace_id") shouldNotBe lines[1].text("trace_id")
    }

    @Test
    fun `a run started inside another trace still starts its own`(output: CapturedOutput) {
        // given
        val outer = tracer.nextSpan().name("test").start()

        // when
        tracer.withSpan(outer).use { testJobs.counts() }
        outer.end()

        // then
        jobLines(output, TestJobs.COUNTS).single().text("trace_id") shouldNotBe
            outer.context().traceId()
    }

    @Test
    fun `a scheduled task that isn't a job still has its failure logged`(output: CapturedOutput) {
        // given
        val marker = UUID.randomUUID().toString()

        // when
        scheduler
            .schedule({
                error("Not a job, $marker")
            }, Instant.now())
            .get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        LogLines
            .from(output, LoggedFailures::class.java.name)
            .single { it.text("stack_trace").orEmpty().contains(marker) }
            .text("level") shouldBe "ERROR"
    }

    @Test
    fun `a failed run writes one error line, which the scheduler doesn't repeat`(
        output: CapturedOutput,
    ) {
        // when
        scheduler.schedule({ testJobs.fails() }, Instant.now()).get(WAIT_SECONDS, TimeUnit.SECONDS)

        // then
        val line = jobLines(output, TestJobs.FAILS).single()
        line.text("level") shouldBe "ERROR"
        line.text("outcome") shouldBe "failed"
        output.out shouldNotContain "Unexpected error occurred in scheduled task"
        LogLines.from(output, LoggedFailures::class.java.name).shouldBeEmpty()
    }

    private fun jobLines(
        output: CapturedOutput,
        job: String,
    ) = LogLines.from(output, Jobs::class.java.name).filter { it.text("job") == job }

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
