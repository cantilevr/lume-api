package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.DenyingPermissionGate
import com.lumeserve.api.platform.security.NoProductGate
import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.platform.testing.fixtures.module.TestUseCase
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.support.StaticListableBeanFactory
import tools.jackson.databind.json.JsonMapper
import java.sql.Connection
import java.time.Clock

class DispatcherStartupTest {
    @Test
    fun `two use cases that take one type stop the dispatcher`() {
        // given
        val useCases = provider(TestUseCase(), AnotherTestUseCase())

        // when
        val refused = shouldThrow<IllegalStateException> { dispatcherOf(useCases) }

        // then
        refused.message shouldContain "${TestCommand::class.java.name} is taken by"
    }

    @Test
    fun `a use case that is neither a command's nor a query's stops the dispatcher`() {
        // given
        val useCases = provider(NeitherUseCase())

        // when
        val refused = shouldThrow<IllegalStateException> { dispatcherOf(useCases) }

        // then
        refused.message shouldContain "exactly one of CommandUseCase or QueryUseCase"
    }

    private fun dispatcherOf(useCases: ObjectProvider<UseCase<*, *>>) =
        Dispatcher(
            useCases,
            DenyingPermissionGate(),
            NoProductGate(),
            UnusedLog,
            CommandJson(JsonMapper()),
            Clock.systemUTC(),
        )

    private fun provider(vararg useCases: UseCase<*, *>): ObjectProvider<UseCase<*, *>> {
        val factory = StaticListableBeanFactory()
        useCases.forEachIndexed { index, useCase -> factory.addBean("useCase$index", useCase) }
        return factory.getBeanProvider(UseCase::class.java)
    }

    private object UnusedLog : CommandLog {
        override fun claim(
            account: AccountId,
            id: CommandId,
            hash: ByteArray,
        ): Claim = error("never claimed")

        override fun log(
            connection: Connection,
            entry: LogEntry,
        ) = error("never logged")

        override fun finish(
            id: CommandId,
            run: RunId,
            result: String,
        ) = error("never finished")

        override fun release(
            id: CommandId,
            run: RunId,
        ) = error("never released")

        override fun clearResults() = error("never cleared")
    }

    private class AnotherTestUseCase : CommandUseCase<TestCommand, CurrentCall> {
        override val permission = TestPermissions.WIDGETS_ADD

        override fun execute(input: TestCommand): CurrentCall = error("never run")
    }

    private class NeitherUseCase : UseCase<TestCommand, Unit> {
        override val permission = TestPermissions.WIDGETS_ADD

        override fun execute(input: TestCommand) = Unit
    }
}
