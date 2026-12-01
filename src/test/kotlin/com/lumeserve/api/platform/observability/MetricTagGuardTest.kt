package com.lumeserve.api.platform.observability

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldContain
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

class MetricTagGuardTest {
    private val app =
        ApplicationContextRunner()
            .withConfiguration(
                AutoConfigurations.of(
                    MetricsAutoConfiguration::class.java,
                    CompositeMeterRegistryAutoConfiguration::class.java,
                    SimpleMetricsExportAutoConfiguration::class.java,
                ),
            ).withBean(MetricTagGuard::class.java)

    @Test
    fun `a meter tagged with an id stops the app at startup`() {
        app.withUserConfiguration(CountsByAccount::class.java).run { context ->
            context.startupFailure.shouldNotBeNull()
            generateSequence(context.startupFailure) { it.cause }.last().message shouldContain
                "account_id"
        }
    }

    @Test
    fun `a meter tagged from a closed set starts`() {
        app.withUserConfiguration(CountsByOutcome::class.java).run { context ->
            context.startupFailure.shouldBeNull()
        }
    }

    @Configuration(proxyBeanMethods = false)
    class CountsByAccount {
        @Bean
        fun counted(meters: MeterRegistry) = meters.counter("lume.test", "account_id", "a")
    }

    @Configuration(proxyBeanMethods = false)
    class CountsByOutcome {
        @Bean
        fun counted(meters: MeterRegistry) = meters.counter("lume.test", "outcome", "done")
    }
}
