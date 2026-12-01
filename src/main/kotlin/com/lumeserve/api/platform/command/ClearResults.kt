package com.lumeserve.api.platform.command

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
class ClearResults(
    private val log: CommandLog,
) {
    @Scheduled(cron = "0 0 * * * *")
    @SchedulerLock(name = "clear-results")
    fun clear() {
        log.clearResults()
    }
}
