package com.lumeserve.api.platform.event

import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.stereotype.Component

@Component
class EventMetrics(
    private val deliveries: EventDeliveries,
    private val meters: MeterRegistry,
    private val beans: ListableBeanFactory,
) : SmartInitializingSingleton {
    override fun afterSingletonsInstantiated() {
        val names = Listeners.namesIn(beans)
        val twice =
            names
                .groupingBy { it }
                .eachCount()
                .filterValues { it > 1 }
                .keys
        check(twice.isEmpty()) {
            "A listener's name is its id in the event registry, so no two listeners share one: " +
                twice.joinToString()
        }
        names.forEach { listener ->
            Gauge
                .builder("lume.event.stuck") { stuck(listener) }
                .tag("listener", listener)
                .register(meters)
        }
    }

    fun stuck(listener: String): Double = deliveries.stuck(listener).toDouble()
}
