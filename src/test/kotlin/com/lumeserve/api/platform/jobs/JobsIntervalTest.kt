package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.event.EventRetryJob
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.micrometer.tracing.Tracer
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.beans.factory.support.DefaultListableBeanFactory
import org.springframework.beans.factory.support.RootBeanDefinition
import org.springframework.mock.env.MockEnvironment
import org.springframework.scheduling.annotation.Scheduled
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

class JobsIntervalTest {
    @Test
    fun `a daily job shows a day`() {
        // given
        val beans = beansOf(DailyJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval shouldBe 86_400.0
    }

    @Test
    fun `retry-events shows a minute, from lume events retry-cron's default`() {
        // given
        val beans = beansOf(EventRetryJob::class.java)

        // when
        val interval = intervalOf(beans, "retry-events")

        // then
        interval shouldBe 60.0
    }

    @Test
    fun `a cron read from a setting shows the setting's interval`() {
        // given
        val beans = beansOf(EventRetryJob::class.java)
        val environment = MockEnvironment().withProperty("lume.events.retry-cron", "0 */5 * * * *")

        // when
        val interval = intervalOf(beans, "retry-events", environment)

        // then
        interval shouldBe 300.0
    }

    @Test
    fun `a schedule with uneven gaps shows its longest gap`() {
        // given
        val beans = beansOf(WeekdayJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval shouldBe 3 * 86_400.0
    }

    @Test
    fun `a method scheduled twice shows the longest gap between all its runs`() {
        // given
        val beans = beansOf(TwiceDailyJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval shouldBe 20 * 3_600.0
    }

    @Test
    fun `schedules of different frequencies show the longest gap between all their runs`() {
        // given
        val beans = beansOf(HourlyAndDailyJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval shouldBe 3_600.0
    }

    @Test
    fun `a fixed rate shows its rate`() {
        // given
        val beans = beansOf(FixedRateJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval shouldBe 300.0
    }

    @Test
    fun `a fixed delay in a short form shows that duration`() {
        // given
        val beans = beansOf(FixedDelayJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval shouldBe 7_200.0
    }

    @Test
    fun `a fixed rate under a second shows its fraction`() {
        // given
        val beans = beansOf(HalfSecondJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval shouldBe 0.5
    }

    @Test
    fun `a fixed rate beside a cron shows the fixed rate`() {
        // given
        val beans = beansOf(FixedAndCronJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval shouldBe 60.0
    }

    @Test
    fun `a job whose schedule is off shows none`() {
        // given
        val beans = beansOf(OffJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval.shouldBeNull()
    }

    @Test
    fun `a lock with no schedule shows none`() {
        // given
        val beans = beansOf(UnscheduledJob::class.java)

        // when
        val interval = intervalOf(beans, JOB)

        // then
        interval.shouldBeNull()
    }

    private fun beansOf(type: Class<*>): ListableBeanFactory =
        DefaultListableBeanFactory().apply {
            registerBeanDefinition(
                "job",
                RootBeanDefinition(type),
            )
        }

    private fun intervalOf(
        beans: ListableBeanFactory,
        job: String,
        environment: MockEnvironment = MockEnvironment(),
    ): Double? {
        val meters = SimpleMeterRegistry()
        Jobs(clock, meters, beans, Tracer.NOOP, environment).afterSingletonsInstantiated()
        return meters
            .find("lume.job.interval")
            .tag("job", job)
            .gauge()
            ?.value()
    }

    class DailyJob {
        @Scheduled(cron = "0 15 4 * * *", zone = "UTC")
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

    class HourlyAndDailyJob {
        @Scheduled(cron = "0 0 * * * *", zone = "UTC")
        @Scheduled(cron = "0 15 4 * * *", zone = "UTC")
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class FixedRateJob {
        @Scheduled(fixedRate = 5, timeUnit = TimeUnit.MINUTES)
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class FixedDelayJob {
        @Scheduled(fixedDelayString = "2h")
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class HalfSecondJob {
        @Scheduled(fixedRate = 500)
        @SchedulerLock(name = JOB)
        fun run() = Unit
    }

    class FixedAndCronJob {
        @Scheduled(fixedRate = 1, timeUnit = TimeUnit.MINUTES)
        @Scheduled(cron = "0 15 4 * * *", zone = "UTC")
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
