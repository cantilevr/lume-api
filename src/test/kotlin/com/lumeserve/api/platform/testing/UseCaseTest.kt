package com.lumeserve.api.platform.testing

import com.lumeserve.api.platform.command.Command
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.command.Query
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.module.TestUseCases
import org.junit.jupiter.api.Tag
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Instant

@Tag("slow")
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, FakeFileStore::class, TestUseCases::class)
open class UseCaseTest(
    protected val dispatcher: Dispatcher,
    private val clock: Clock,
) {
    fun <R> send(
        command: Command<R>,
        by: Actor,
        occurredAt: Instant = clock.instant(),
        commandId: CommandId? = CommandId.new(clock),
    ): R = CurrentCall(by, commandId, occurredAt).around { dispatcher.send(command) }

    fun <R> ask(
        query: Query<R>,
        by: Actor,
    ): R = CurrentCall(by, null, clock.instant()).around { dispatcher.ask(query) }
}
