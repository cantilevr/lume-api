package com.lumeserve.api.listing.internal.adapter.job

import com.lumeserve.api.listing.internal.core.application.command.SweepUnusedPhotos
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.jobs.AccountDirectory
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
class UnusedPhotoSweep(
    private val dispatcher: Dispatcher,
    private val accounts: AccountDirectory,
) {
    @Scheduled(cron = "\${lume.photos.sweep-unused-cron:0 30 4 * * *}", zone = "UTC")
    @SchedulerLock(name = "sweep-unused-photos")
    fun run() {
        accounts.openAccounts().forEach { dispatcher.send(SweepUnusedPhotos.Command(it)) }
    }
}
