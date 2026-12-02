package com.lumeserve.api.identity.testing

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.fixtures.module.FixtureCommand
import com.lumeserve.api.shared.AccountId
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@TestComponent
class InCommand(
    private val command: FixtureCommand,
    private val clock: Clock,
) {
    @Transactional
    fun <R> inAccount(
        @InAccount account: AccountId,
        work: () -> R,
    ): R =
        CurrentCall(SystemActor, CommandId.new(clock), clock.instant()).around {
            command.logUnlessRunning(account)
            work()
        }

    fun <R> outside(work: () -> R): R = CurrentCall(SystemActor, null, clock.instant()).around(work)
}
