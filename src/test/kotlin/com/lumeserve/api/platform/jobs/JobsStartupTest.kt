package com.lumeserve.api.platform.jobs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.string.shouldContain
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.micrometer.tracing.Tracer
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.support.StaticListableBeanFactory
import org.springframework.mock.env.MockEnvironment
import org.springframework.scheduling.annotation.Scheduled
import java.time.Clock

class JobsStartupTest {
    @Test
    fun `a scheduled method without a lock stops the API from starting`() {
        // given
        val beans = StaticListableBeanFactory()
        beans.addBean("unlockedJob", UnlockedJob())
        val jobs =
            Jobs(Clock.systemUTC(), SimpleMeterRegistry(), beans, Tracer.NOOP, MockEnvironment())

        // when
        val refused = shouldThrow<IllegalStateException> { jobs.afterSingletonsInstantiated() }

        // then
        refused.message shouldContain "${UnlockedJob::class.java.name}.sweep"
    }

    @Test
    fun `a method scheduled twice without a lock stops the API from starting`() {
        // given
        val beans = StaticListableBeanFactory()
        beans.addBean("twiceJob", TwiceJob())
        val jobs =
            Jobs(Clock.systemUTC(), SimpleMeterRegistry(), beans, Tracer.NOOP, MockEnvironment())

        // when
        val refused = shouldThrow<IllegalStateException> { jobs.afterSingletonsInstantiated() }

        // then
        refused.message shouldContain "${TwiceJob::class.java.name}.sweep"
    }

    @Test
    fun `a lock name with a placeholder stops the API from starting`() {
        // given
        val beans = StaticListableBeanFactory()
        beans.addBean("placeholderJob", PlaceholderJob())
        val jobs =
            Jobs(Clock.systemUTC(), SimpleMeterRegistry(), beans, Tracer.NOOP, MockEnvironment())

        // when
        val refused = shouldThrow<IllegalStateException> { jobs.afterSingletonsInstantiated() }

        // then
        refused.message shouldContain "\${lume.env}-sweep"
    }

    class TwiceJob {
        @Scheduled(cron = "0 0 3 * * *")
        @Scheduled(cron = "0 0 15 * * *")
        fun sweep() = Unit
    }

    class PlaceholderJob {
        @Scheduled(cron = "@daily")
        @SchedulerLock(name = "\${lume.env}-sweep")
        fun sweep() = Unit
    }

    class UnlockedJob {
        @Scheduled(cron = "@daily")
        fun sweep() = Unit
    }
}
