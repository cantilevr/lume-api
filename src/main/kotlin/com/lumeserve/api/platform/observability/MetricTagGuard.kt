package com.lumeserve.api.platform.observability

import io.micrometer.core.instrument.Meter
import io.micrometer.core.instrument.config.MeterFilter
import org.springframework.stereotype.Component

@Component
class MetricTagGuard : MeterFilter {
    override fun map(id: Meter.Id): Meter.Id {
        val ids = id.tags.map { it.key }.filter { it.endsWith(ID_SUFFIX) }
        check(ids.isEmpty()) {
            "${id.name} is tagged with an id (${ids.joinToString()}); ids go in traces and logs, not metrics"
        }
        return id
    }

    private companion object {
        const val ID_SUFFIX = "_id"
    }
}
