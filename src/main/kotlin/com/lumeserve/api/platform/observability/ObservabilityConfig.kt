package com.lumeserve.api.platform.observability

import io.micrometer.core.instrument.Meter
import io.micrometer.core.instrument.config.MeterFilter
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

    @Bean
    fun useCaseWithoutErrorTag(): MeterFilter =
        object : MeterFilter {
            override fun map(id: Meter.Id): Meter.Id =
                if (id.name == UseCaseObservations.NAME) {
                    id.replaceTags(id.tags.filter { it.key != ERROR_TAG })
                } else {
                    id
                }
        }

    private companion object {
        const val ERROR_TAG = "error"
    }
}

object Machinery {
    private val PREFIXES = listOf("/health", "/actuator")

    fun isAddress(path: String): Boolean = PREFIXES.any { path == it || path.startsWith("$it/") }
}
