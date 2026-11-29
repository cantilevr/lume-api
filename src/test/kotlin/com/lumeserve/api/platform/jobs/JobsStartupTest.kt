package com.lumeserve.api.platform.jobs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.string.shouldContain
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.support.StaticListableBeanFactory
import org.springframework.scheduling.annotation.Scheduled
import java.time.Clock

class JobsStartupTest {
    @Test
    fun `a scheduled method without a lock stops the API from starting`() {
        // given
        val beans = StaticListableBeanFactory()
        beans.addBean("unlockedJob", UnlockedJob())
        val jobs = Jobs(Clock.systemUTC(), SimpleMeterRegistry(), beans)

        // when
        val refused = shouldThrow<IllegalStateException> { jobs.afterSingletonsInstantiated() }

        // then
        refused.message shouldContain "${UnlockedJob::class.java.name}.sweep"
    }

    class UnlockedJob {
        @Scheduled(cron = "@daily")
        fun sweep() = Unit
    }
}
