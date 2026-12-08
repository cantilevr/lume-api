package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.jobs.AccountDirectory
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration

@Component
class DeleteOldCommands(
    private val accounts: AccountDirectory,
    private val log: CommandLog,
    private val clock: Clock,
) {
    @Scheduled(cron = "\${lume.commands.delete-old-cron:0 15 3 * * *}", zone = "UTC")
    @SchedulerLock(name = "delete-old-commands")
    fun run(): Int? {
        val before = clock.instant().minus(KEPT)
        return accounts.openAccounts().sumOf { log.deleteOld(it, before) }
    }

    companion object {
        val KEPT: Duration = Duration.ofDays(90)
    }
}
