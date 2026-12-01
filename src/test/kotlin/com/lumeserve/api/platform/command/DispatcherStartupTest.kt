package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.observability.UseCaseObservations
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.DenyingPermissionGate
import com.lumeserve.api.platform.security.NoProductGate
import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.platform.testing.fixtures.module.TestUseCase
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.string.shouldContain
import io.micrometer.observation.ObservationRegistry
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.support.StaticListableBeanFactory
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Instant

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
            UseCaseObservations(ObservationRegistry.NOOP),
        )

    private fun provider(vararg useCases: UseCase<*, *>): ObjectProvider<UseCase<*, *>> {
        val factory = StaticListableBeanFactory()
        useCases.forEachIndexed { index, useCase -> factory.addBean("useCase$index", useCase) }
        return factory.getBeanProvider(UseCase::class.java)
    }

    private object UnusedLog : CommandLog {
        override fun claim(
            account: AccountId,
            entry: LogEntry,
            hash: ByteArray,
        ): Claim = error("never claimed")

        override fun written(
            account: AccountId,
            command: RunningCommand,
        ) = error("never written")

        override fun finish(
            account: AccountId,
            id: CommandId,
            run: RunId,
            answer: String,
        ) = error("never finished")

        override fun deleteOld(
            account: AccountId,
            before: Instant,
        ): Int = error("never deleted")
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
