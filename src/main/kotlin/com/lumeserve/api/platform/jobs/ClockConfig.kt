package com.lumeserve.api.platform.jobs

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.Duration

@Configuration
class ClockConfig {
    @Bean
    fun clock(): Clock = Clock.tick(Clock.systemUTC(), Duration.ofNanos(NANOS_PER_MICRO))

    private companion object {
        const val NANOS_PER_MICRO = 1_000L
    }
}
