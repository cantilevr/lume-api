package com.lumeserve.api.platform.observability

import io.micrometer.core.instrument.Meter
import io.micrometer.core.instrument.config.MeterFilter
import org.springframework.stereotype.Component

@Component
class MetricTagGuard : MeterFilter {
    override fun map(id: Meter.Id): Meter.Id {
        val ids = id.tags.map { it.key }.filter { NAMED_LIKE_AN_ID.containsMatchIn(it) }
        check(ids.isEmpty()) {
            "${id.name} is tagged with an id (${ids.joinToString()}); ids go in traces and logs, not metrics"
        }
        return id
    }

    private companion object {
        val NAMED_LIKE_AN_ID = Regex("[^A-Za-z0-9]id$|[a-z0-9]Id$")
    }
}
