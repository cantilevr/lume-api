package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.testing.IntegrationTest
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldContain
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@IntegrationTest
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
        // given
        val counting = app.withUserConfiguration(CountsByAccount::class.java)

        // when
        counting.run { context ->
            // then
            context.startupFailure.shouldNotBeNull()
            generateSequence(context.startupFailure) { it.cause }.last().message shouldContain
                "account_id"
        }
    }

    @Test
    fun `a meter tagged from a closed set starts`() {
        // given
        val counting = app.withUserConfiguration(CountsByOutcome::class.java)

        // when
        counting.run { context ->
            // then
            context.startupFailure.shouldBeNull()
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["account_id", "account.id", "account-id", "accountId"])
    fun `a meter made on first use with a tag named like an id is refused`(tag: String) {
        app.run { context ->
            // given
            val meters = context.getBean(MeterRegistry::class.java)

            // when
            val refused = shouldThrow<IllegalStateException> { meters.timer("lume.test", tag, "a") }

            // then
            refused.message shouldContain tag
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["id", "valid", "android", "outcome"])
    fun `a tag that only ends in the letters id is allowed`(tag: String) {
        app.run { context ->
            // given
            val meters = context.getBean(MeterRegistry::class.java)

            // when
            val timer = meters.timer("lume.test", tag, "a")

            // then
            timer.id.getTag(tag).shouldNotBeNull()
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
