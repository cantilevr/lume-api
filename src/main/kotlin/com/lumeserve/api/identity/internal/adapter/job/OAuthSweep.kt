package com.lumeserve.api.identity.internal.adapter.job

import com.lumeserve.api.identity.internal.core.application.command.DeleteDeadOAuthData
import com.lumeserve.api.platform.command.Dispatcher
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
class OAuthSweep(
    private val dispatcher: Dispatcher,
) {
    @Scheduled(cron = "\${lume.oauth.sweep-cron:0 0 5 * * *}", zone = "UTC")
    @SchedulerLock(name = "sweep-oauth")
    fun run(): Int? = dispatcher.send(DeleteDeadOAuthData.Command)
}
