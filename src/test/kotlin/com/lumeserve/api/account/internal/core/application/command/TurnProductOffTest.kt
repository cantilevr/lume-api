package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.identity.testing.DeclaredTestPermissions
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.module.TestProductCommand
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Import(
    AccountFixtures::class,
    IdentityFixtures::class,
    DeclaredTestPermissions::class,
    CommandRows::class,
)
@Suppress("LongParameterList")
class TurnProductOffTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountApi,
    private val builder: AccountBuilder,
    private val commands: CommandRows,
    private val rows: AccountRows,
    private val people: PersonBuilder,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `A product that's on` {
        @Test
        fun `is turned off, keeping the others, without raising the version`() {
            // given
            val account = builder.anAccount(products = setOf(Module.MENU, Module.CELLAR))
            val before = commands.changes(account.id).size
            val id = CommandId.new(clock)

            // when
            turnOff(account.id, Module.CELLAR, id)

            // then
            accounts.get(account.id).products shouldBe setOf(Module.MENU)
            commands.logged(account.id, id)?.name shouldBe "account:products:turn-off"
            commands
                .changes(
                    account.id,
                ).drop(before)
                .map { it.command to it.table } shouldContainExactly
                listOf(id to "account.account_product")
            builder.load(account.id).version shouldBe account.version
        }

        @Test
        fun `waits for a writer holding the account, then turns it off`() {
            // given
            val account = builder.anAccount(products = setOf(Module.CELLAR))
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val holder = AtomicInteger()
            val threads = Executors.newVirtualThreadPerTaskExecutor()
            val holding = threads.submit { rows.holdingLock(account.id, held, release, holder) }
            held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

            // when
            val turning = threads.submit { turnOff(account.id, Module.CELLAR) }
            eventually { rows.waitingBehind(holder.get()) shouldBe 1 }
            release.countDown()

            // then
            holding.get(WAIT_SECONDS, TimeUnit.SECONDS)
            turning.get(WAIT_SECONDS, TimeUnit.SECONDS)
            accounts.get(account.id).products shouldBe emptySet()
            threads.close()
        }

        @Test
        fun `refuses its use cases once it's off, and runs them again once it's back on`() {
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
    }

    @Nested
    inner class `A product that's already off` {
        @Test
        fun `changes nothing`() {
            // given
            val account = builder.anAccount(products = setOf(Module.MENU))
            val before = commands.changes(account.id).size

            // when
            turnOff(account.id, Module.CELLAR)

            // then
            accounts.get(account.id).products shouldBe setOf(Module.MENU)
            commands.changes(account.id).size shouldBe before
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `an account that doesn't exist`() {
            // when
            val refused =
                shouldThrow<NotFound> { turnOff(AccountId(UUID.randomUUID()), Module.CELLAR) }

            // then
            refused.code.key shouldBe "account.account.not_found"
        }
    }

    private fun turnOff(
        account: AccountId,
        product: Module,
        id: CommandId = CommandId.new(clock),
    ) = send(TurnProductOff.Command(account, product), by = AdminActor, commandId = id)

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
