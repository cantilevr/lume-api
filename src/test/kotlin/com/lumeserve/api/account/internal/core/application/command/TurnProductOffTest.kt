package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.DeclaredTestPermissions
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.module.TestProductCommand
import com.lumeserve.api.platform.testing.fixtures.refusalCode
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

@Import(
    AccountFixtures::class,
    IdentityFixtures::class,
    DeclaredTestPermissions::class,
    CommandRows::class,
)
class TurnProductOffTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val accounts: AccountApi,
    private val builder: AccountBuilder,
    private val commands: CommandRows,
    private val people: PersonBuilder,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `turns the product off, keeping the others, without raising the version`() {
        // given
        val account = builder.anAccount(products = setOf(Module.MENU, Module.CELLAR))
        val before = commands.changes(account.id).size

        // when
        turnOff(account.id, Module.CELLAR)

        // then
        accounts.get(account.id).products shouldBe setOf(Module.MENU)
        val logged = commands.ids(account.id).map { commands.logged(account.id, CommandId(it)) }
        logged.map { it?.name } shouldContain "account:products:turn-off"
        commands.changes(account.id).drop(before).map { it.table } shouldContainExactly
            listOf("account.account_product")
        builder.load(account.id).version shouldBe account.version
    }

    @Test
    fun `changes nothing when the product is already off`() {
        // given
        val account = builder.anAccount(products = setOf(Module.MENU))
        val before = commands.changes(account.id).size

        // when
        turnOff(account.id, Module.CELLAR)

        // then
        accounts.get(account.id).products shouldBe setOf(Module.MENU)
        commands.changes(account.id).size shouldBe before
    }

    @Test
    fun `refuses the product's use cases once it's off, and runs them again once it's back on`() {
        // given
        val account = builder.anAccount(products = setOf(Module.CELLAR))
        val owner = people.anOwner(account.id)
        val before = attempt { send(TestProductCommand(account.id), by = owner.actor) }

        // when
        turnOff(account.id, Module.CELLAR)
        val off = attempt { send(TestProductCommand(account.id), by = owner.actor) }
        send(TurnProductOn.Command(account.id, Module.CELLAR), by = AdminActor)
        val on = attempt { send(TestProductCommand(account.id), by = owner.actor) }

        // then
        before.isSuccess shouldBe true
        refusalCode(off) shouldBe "product.off"
        on.isSuccess shouldBe true
    }

    @Test
    fun `refuses an account that doesn't exist`() {
        // when
        val refused =
            shouldThrow<NotFound> { turnOff(AccountId(UUID.randomUUID()), Module.CELLAR) }

        // then
        refused.code.key shouldBe "account.account.not_found"
    }

    private fun turnOff(
        account: AccountId,
        product: Module,
    ) = send(TurnProductOff.Command(account, product), by = AdminActor)
}
