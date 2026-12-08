package com.lumeserve.api.identity.internal.adapter.job

import com.lumeserve.api.identity.internal.core.application.command.DeleteEndedSessions
import com.lumeserve.api.platform.command.Dispatcher
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
class EndedSessionSweep(
    private val dispatcher: Dispatcher,
) {
    @Scheduled(cron = "\${lume.sessions.sweep-ended-cron:0 0 4 * * *}", zone = "UTC")
    @SchedulerLock(name = "sweep-ended-sessions")
    fun run(): Int? = dispatcher.send(DeleteEndedSessions.Command)
}
