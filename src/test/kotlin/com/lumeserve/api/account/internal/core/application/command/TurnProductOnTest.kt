package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, CommandRows::class)
class TurnProductOnTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val accounts: AccountApi,
    private val builder: AccountBuilder,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `turns the product on, keeping the others, without raising the version`() {
        // given
        val account = builder.anAccount(products = setOf(Module.MENU))
        val before = commands.changes(account.id).size

        // when
        turnOn(account.id, Module.CELLAR)

        // then
        accounts.get(account.id).products shouldBe setOf(Module.MENU, Module.CELLAR)
        val logged = commands.ids(account.id).map { commands.logged(account.id, CommandId(it)) }
        logged.map { it?.name } shouldContain "account:products:turn-on"
        commands.changes(account.id).drop(before).map { it.table } shouldContainExactly
            listOf("account.account_product")
        builder.load(account.id).version shouldBe account.version
    }

    @Test
    fun `changes nothing when the product is already on`() {
        // given
        val account = builder.anAccount(products = setOf(Module.CELLAR))
        val before = commands.changes(account.id).size

        // when
        turnOn(account.id, Module.CELLAR)

        // then
        accounts.get(account.id).products shouldBe setOf(Module.CELLAR)
        commands.changes(account.id).size shouldBe before
    }

    @Test
    fun `refuses an account that doesn't exist`() {
        // when
        val refused =
            shouldThrow<NotFound> { turnOn(AccountId(UUID.randomUUID()), Module.CELLAR) }

        // then
        refused.code.key shouldBe "account.account.not_found"
    }

    private fun turnOn(
        account: AccountId,
        product: Module,
    ) = send(TurnProductOn.Command(account, product), by = AdminActor)
}
