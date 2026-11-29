package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.module.TestJobs
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.MeterRegistry
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.aop.aspectj.AbstractAspectJAdvice
import org.springframework.aop.framework.Advised
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration
import java.time.OffsetDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Import(TestJobs::class)
class JobLockTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val testJobs: TestJobs,
    private val db: DSLContext,
    private val meters: MeterRegistry,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `the lock wraps the run, so a run that doesn't get the lock is never measured`() {
        // given
        val proxy = Advised::class.java.cast(testJobs)

        // when
        val order =
            proxy.advisors.map {
                when {
                    it.javaClass.simpleName == "MethodProxyScheduledLockAdvisor" -> "lock"

                    (it.advice as? AbstractAspectJAdvice)?.aspectJAdviceMethod?.declaringClass ==
                        Jobs::class.java -> "run"

                    else -> "other"
                }
            }

        // then
        order.filter { it != "other" } shouldBe listOf("lock", "run")
    }

    @Test
    fun `a daily job runs once when a second instance starts it while the first is running`() {
        // given
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val firstInstance = Executors.newSingleThreadExecutor()
        val first = firstInstance.submit { testJobs.daily(started, release) }
        started.await(TestJobs.WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

        // when
        testJobs.daily(started, release)
        release.countDown()
        first.get(TestJobs.WAIT_SECONDS, TimeUnit.SECONDS)
        firstInstance.shutdown()

        // then
        testJobs.dailyRuns.get() shouldBe 1
        meters
            .find(
                "lume.job.run",
            ).tag("job", TestJobs.DAILY)
            .timers()
            .sumOf { it.count() } shouldBe
            1
        val (lockedAt, lockUntil) =
            db
                .fetchSingle(
                    "select locked_at, lock_until from platform.shedlock where name = ?",
                    TestJobs.DAILY,
                ).let {
                    it.get(0, OffsetDateTime::class.java) to
                        it.get(1, OffsetDateTime::class.java)
                }
        Duration.between(lockedAt, lockUntil) shouldBeGreaterThanOrEqualTo Duration.ofMinutes(1)
    }

    @Test
    fun `every connection works in UTC, whatever the JVM's zone`() {
        // when
        val zone = db.fetchValue("show time zone")

        // then
        zone shouldBe "UTC"
    }
}
