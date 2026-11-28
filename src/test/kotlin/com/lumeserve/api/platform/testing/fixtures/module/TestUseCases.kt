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
import org.springframework.boot.test.context.TestComponent
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(
    TestUseCase::class,
    TestQueryUseCase::class,
    TestOutsideUseCase::class,
    TestProductUseCase::class,
)
class TestUseCases

object TestPermissions {
    val WIDGETS_ADD = Permission(Module.ACCOUNT, "widgets", "add")
    val WIDGETS_READ = Permission(Module.ACCOUNT, "widgets", "read")
    val WIDGETS_COUNT_ALL = Permission(Module.ACCOUNT, "widgets", "count-all")
    val WINES_ADD = Permission(Module.CELLAR, "wines", "add")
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
