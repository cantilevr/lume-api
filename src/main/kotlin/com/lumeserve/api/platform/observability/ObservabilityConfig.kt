package com.lumeserve.api.platform.observability

import io.micrometer.observation.ObservationPredicate
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.server.observation.ServerRequestObservationContext

@Configuration
class ObservabilityConfig {
    @Bean
    fun untracedAddresses(): ObservationPredicate =
        ObservationPredicate { _, context ->
            context !is ServerRequestObservationContext ||
                context.carrier?.requestURI?.let(Machinery::isAddress) != true
        }
}

object Machinery {
    private val PREFIXES = listOf("/health", "/actuator")

    fun isAddress(path: String): Boolean = PREFIXES.any { path == it || path.startsWith("$it/") }
}
