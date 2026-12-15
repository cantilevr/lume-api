package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.Command
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.Query
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import org.slf4j.MDC
import org.springframework.boot.test.context.TestComponent
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(
    TestUseCase::class,
    TestQueryUseCase::class,
    TestOutsideUseCase::class,
    TestProductUseCase::class,
    TestProductQueryUseCase::class,
    TestPublicProductUseCase::class,
    CountedUseCase::class,
    CountedOutsideUseCase::class,
    ContextSeenUseCase::class,
    FailingUseCase::class,
    Recorder::class,
)
class TestUseCases

object TestPermissions {
    val WIDGETS_ADD = Permission(Module.ACCOUNT, "widgets", "add")
    val WIDGETS_READ = Permission(Module.ACCOUNT, "widgets", "read")
    val WIDGETS_COUNT_ALL = Permission(Module.ACCOUNT, "widgets", "count-all")
    val WINES_ADD = Permission(Module.CELLAR, "wines", "add")
    val WINES_READ = Permission(Module.CELLAR, "wines", "read")
    val WIDGETS_COUNT = Permission(Module.ACCOUNT, "widgets", "count")
    val WIDGETS_COUNT_OUTSIDE = Permission(Module.ACCOUNT, "widgets", "count-outside")
    val WIDGETS_LOOK = Permission(Module.ACCOUNT, "widgets", "look")
    val WIDGETS_BREAK = Permission(Module.ACCOUNT, "widgets", "break")
}

data class TestCommand(
    override val account: AccountId,
) : Command<CurrentCall>,
    ForAccount

data class TestQuery(
    override val account: AccountId,
) : Query<CurrentCall>,
    ForAccount

data object TestOutsideCommand : Command<CurrentCall>

data class TestProductCommand(
    override val account: AccountId,
) : Command<CurrentCall>,
    ForAccount

@TestComponent
class TestUseCase : CommandUseCase<TestCommand, CurrentCall> {
    override val permission = TestPermissions.WIDGETS_ADD

    override fun execute(input: TestCommand): CurrentCall = CurrentCall.get()
}

@TestComponent
class TestQueryUseCase : QueryUseCase<TestQuery, CurrentCall> {
    override val permission = TestPermissions.WIDGETS_READ

    override fun execute(input: TestQuery): CurrentCall = CurrentCall.get()
}

@TestComponent
class TestOutsideUseCase : CommandUseCase<TestOutsideCommand, CurrentCall> {
    override val permission = TestPermissions.WIDGETS_COUNT_ALL

    override fun execute(input: TestOutsideCommand): CurrentCall = CurrentCall.get()
}

@TestComponent
class TestProductUseCase : CommandUseCase<TestProductCommand, CurrentCall> {
    override val permission = TestPermissions.WINES_ADD

    override fun execute(input: TestProductCommand): CurrentCall = CurrentCall.get()
}

data class TestProductQuery(
    override val account: AccountId,
) : Query<CurrentCall>,
    ForAccount

@TestComponent
class TestProductQueryUseCase : QueryUseCase<TestProductQuery, CurrentCall> {
    override val permission = TestPermissions.WINES_READ

    override fun execute(input: TestProductQuery): CurrentCall = CurrentCall.get()
}

data object TestPublicProductQuery : Query<CurrentCall>

@TestComponent
class TestPublicProductUseCase : QueryUseCase<TestPublicProductQuery, CurrentCall> {
    override val permission = TestPermissions.WINES_READ

    override fun execute(input: TestPublicProductQuery): CurrentCall = CurrentCall.get()
}

data class CountedCommand(
    override val account: AccountId,
    val name: String,
    val writes: Boolean = true,
    val ending: Recorder.Ending = Recorder.Ending.COMMITS,
    val readsFirst: Boolean = false,
    val writesTwice: Boolean = false,
) : Command<Counted>,
    ForAccount

data class CountedOutsideCommand(
    val name: String,
    val writesIn: AccountId? = null,
    val writesTwice: Boolean = false,
) : Command<Counted>

data class Counted(
    val runs: Int,
    val commandIdSeen: String?,
)

@TestComponent
class CountedUseCase(
    private val recorder: Recorder,
) : CommandUseCase<CountedCommand, Counted> {
    override val permission = TestPermissions.WIDGETS_COUNT

    override fun execute(input: CountedCommand): Counted {
        val runs = recorder.run(input.name)
        if (input.readsFirst) recorder.widgets(input.account, input.name)
        val seen =
            if (input.writes) {
                recorder.write(
                    input.account,
                    input.name,
                    input.ending,
                )
            } else {
                null
            }
        if (input.writesTwice) recorder.write(input.account, input.name, input.ending)
        return Counted(runs, seen)
    }
}

@TestComponent
class CountedOutsideUseCase(
    private val recorder: Recorder,
) : CommandUseCase<CountedOutsideCommand, Counted> {
    override val permission = TestPermissions.WIDGETS_COUNT_OUTSIDE

    override fun execute(input: CountedOutsideCommand): Counted {
        val runs = recorder.run(input.name)
        val seen = input.writesIn?.let { recorder.write(it, input.name, Recorder.Ending.COMMITS) }
        if (input.writesTwice) {
            recorder.write(checkNotNull(input.writesIn), input.name, Recorder.Ending.COMMITS)
        }
        return Counted(runs, seen)
    }
}

data class ContextSeenCommand(
    override val account: AccountId,
) : Command<Map<String, String>>,
    ForAccount

@TestComponent
class ContextSeenUseCase : CommandUseCase<ContextSeenCommand, Map<String, String>> {
    override val permission = TestPermissions.WIDGETS_LOOK

    override fun execute(input: ContextSeenCommand): Map<String, String> =
        MDC.getCopyOfContextMap().orEmpty()
}

data class FailingQuery(
    override val account: AccountId,
) : Query<Unit>,
    ForAccount

@TestComponent
class FailingUseCase : QueryUseCase<FailingQuery, Unit> {
    override val permission = TestPermissions.WIDGETS_BREAK

    override fun execute(input: FailingQuery): Unit = error("the use case broke")
}
