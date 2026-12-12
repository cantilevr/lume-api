package com.lumeserve.api.cellar.internal.adapter.job

import com.lumeserve.api.cellar.internal.core.application.command.SweepUnusedFiles
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.jobs.AccountDirectory
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
class UnusedCellarFileSweep(
    private val dispatcher: Dispatcher,
    private val accounts: AccountDirectory,
) {
    @Scheduled(cron = "\${lume.cellar-files.sweep-unused-cron:0 45 4 * * *}", zone = "UTC")
    @SchedulerLock(name = "sweep-unused-cellar-files")
    fun run() {
        accounts.openAccounts().forEach { dispatcher.send(SweepUnusedFiles.Command(it)) }
    }
}
