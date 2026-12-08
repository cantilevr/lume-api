package com.lumeserve.api.identity.internal.adapter.job

import com.lumeserve.api.identity.internal.core.application.command.DeleteDeadLinks
import com.lumeserve.api.platform.command.Dispatcher
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
class DeadLinkSweep(
    private val dispatcher: Dispatcher,
) {
    @Scheduled(cron = "\${lume.links.sweep-dead-cron:0 45 3 * * *}", zone = "UTC")
    @SchedulerLock(name = "sweep-dead-links")
    fun run(): Int? = dispatcher.send(DeleteDeadLinks.Command)
}
