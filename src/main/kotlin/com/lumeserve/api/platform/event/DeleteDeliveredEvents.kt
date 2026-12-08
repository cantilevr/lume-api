package com.lumeserve.api.platform.event

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration

@Component
class DeleteDeliveredEvents(
    private val deliveries: EventDeliveries,
    private val clock: Clock,
) {
    @Scheduled(cron = "\${lume.events.delete-delivered-cron:0 30 3 * * *}", zone = "UTC")
    @SchedulerLock(name = "delete-delivered-events")
    fun run(): Int? = deliveries.deleteDelivered(clock.instant().minus(KEPT))

    companion object {
        val KEPT: Duration = Duration.ofDays(90)
    }
}
