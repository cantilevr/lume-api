package com.lumeserve.api.platform.jobs

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.micrometer.tracing.Tracer
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.support.StaticListableBeanFactory
import org.springframework.mock.env.MockEnvironment
import org.springframework.scheduling.annotation.Scheduled
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

class JobIntervalTest {
    private val environment = MockEnvironment().withProperty("test.every-minute", "0 * * * * *")
    private val meters = SimpleMeterRegistry()

    @Nested
    inner class `A job's interval gauge` {
        @Test
        fun `a daily job shows a day`() {
            // when
            val interval = intervalOf(DailyJob())

            // then
            interval shouldBe 86_400.0
        }

        @Test
        fun `a cron read from a setting shows its own interval`() {
            // when
            val interval = intervalOf(EveryMinuteJob())

            // then
            interval shouldBe 60.0
        }

        @Test
        fun `a schedule with uneven gaps shows its longest gap`() {
            // when
            val interval = intervalOf(WeekdayJob())

            // then
            interval shouldBe 3 * 86_400.0
        }

        @Test
        fun `a method scheduled twice shows the longest gap between all its runs`() {
            // when
            val interval = intervalOf(TwiceDailyJob())

            // then
            interval shouldBe 20 * 3_600.0
        }

        @Test
        fun `a fixed rate shows its rate`() {
            // when
            val interval = intervalOf(FixedRateJob())

            // then
            interval shouldBe 300.0
        }

        @Test
        fun `a fixed delay written as a duration shows that duration`() {
            // when
            val interval = intervalOf(FixedDelayJob())

            // then
            interval shouldBe 7_200.0
        }

        @Test
        fun `a job whose schedule is off shows none`() {
            // when
            val interval = intervalOf(OffJob())

            // then
            interval.shouldBeNull()
        }

        @Test
        fun `a lock with no schedule shows none`() {
            // when
            val interval = intervalOf(UnscheduledJob())

            // then
            interval.shouldBeNull()
        }
    }

    private fun intervalOf(job: Any): Double? {
        val beans = StaticListableBeanFactory()
        beans.addBean("job", job)
        Jobs(clock, meters, beans, Tracer.NOOP, environment).afterSingletonsInstantiated()
        return meters
            .find("lume.job.interval")
            .tag("job", JOB)
            .gauge()
            ?.value()
    }

    class DailyJob {
        @Scheduled(cron = "0 15 4 * * *", zone = "UTC")
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class EveryMinuteJob {
        @Scheduled(cron = "\${test.every-minute}")
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class WeekdayJob {
        @Scheduled(cron = "0 0 9 * * MON-FRI", zone = "Europe/Lisbon")
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class TwiceDailyJob {
        @Scheduled(cron = "0 0 2 * * *", zone = "UTC")
        @Scheduled(cron = "0 0 6 * * *", zone = "UTC")
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class FixedRateJob {
        @Scheduled(fixedRate = 5, timeUnit = TimeUnit.MINUTES)
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class FixedDelayJob {
        @Scheduled(fixedDelayString = "PT2H")
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class OffJob {
        @Scheduled(cron = Scheduled.CRON_DISABLED)
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class UnscheduledJob {
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    private companion object {
        const val JOB = "test-job"
        val clock: Clock = Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneOffset.UTC)
    }
}
