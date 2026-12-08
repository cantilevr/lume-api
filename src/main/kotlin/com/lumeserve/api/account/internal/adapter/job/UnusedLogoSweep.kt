package com.lumeserve.api.account.internal.adapter.job

import com.lumeserve.api.account.internal.core.application.command.SweepUnusedLogos
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.jobs.AccountDirectory
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
class UnusedLogoSweep(
    private val dispatcher: Dispatcher,
    private val accounts: AccountDirectory,
) {
    @Scheduled(cron = "\${lume.logos.sweep-unused-cron:0 15 4 * * *}", zone = "UTC")
    @SchedulerLock(name = "sweep-unused-logos")
    fun run() {
        accounts.openAccounts().forEach { dispatcher.send(SweepUnusedLogos.Command(it)) }
    }
}
