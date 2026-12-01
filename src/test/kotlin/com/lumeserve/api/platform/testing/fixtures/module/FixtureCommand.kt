package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.CommandLog
import com.lumeserve.api.platform.command.LogEntry
import com.lumeserve.api.platform.command.RunningCommand
import com.lumeserve.api.shared.AccountId
import org.springframework.boot.test.context.TestComponent
import java.time.Clock

@TestComponent
class FixtureCommand(
    private val log: CommandLog,
) {
    fun logUnlessRunning(account: AccountId) {
        if (RunningCommand.current() != null) return
        val now = Clock.systemUTC().instant()
        val entry =
            LogEntry(
                CommandId.new(Clock.systemUTC()),
                "account:widgets:fixture",
                "system",
                null,
                now,
                now,
            )
        log.written(account, RunningCommand(entry, run = null))
    }
}
