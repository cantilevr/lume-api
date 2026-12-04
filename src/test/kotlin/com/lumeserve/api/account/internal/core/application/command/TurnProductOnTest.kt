package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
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

@Import(AccountFixtures::class, CommandRows::class)
class TurnProductOnTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountApi,
    private val builder: AccountBuilder,
    private val commands: CommandRows,
    private val rows: AccountRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `A product that's off` {
        @Test
        fun `is turned on, keeping the others, without raising the version`() {
            // given
            val account = builder.anAccount(products = setOf(Module.MENU))
            val before = commands.changes(account.id).size
            val id = CommandId.new(clock)

            // when
            turnOn(account.id, Module.CELLAR, id)

            // then
            accounts.get(account.id).products shouldBe setOf(Module.MENU, Module.CELLAR)
            commands.logged(account.id, id)?.name shouldBe "account:products:turn-on"
            commands
                .changes(
                    account.id,
                ).drop(before)
                .map { it.command to it.table } shouldContainExactly
                listOf(id to "account.account_product")
            builder.load(account.id).version shouldBe account.version
        }

        @Test
        fun `two at once for the same product both succeed, the second finding it on`() {
            // given
            val account = builder.anAccount()
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val holder = AtomicInteger()
            val threads = Executors.newVirtualThreadPerTaskExecutor()
            val holding = threads.submit { rows.holdingLock(account.id, held, release, holder) }
            held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

            // when
            val first = threads.submit { turnOn(account.id, Module.CELLAR) }
            val second = threads.submit { turnOn(account.id, Module.CELLAR) }
            eventually { rows.queuedBehind(holder.get()) shouldBe 2 }
            release.countDown()

            // then
            holding.get(WAIT_SECONDS, TimeUnit.SECONDS)
            first.get(WAIT_SECONDS, TimeUnit.SECONDS)
            second.get(WAIT_SECONDS, TimeUnit.SECONDS)
            rows.turnedOnAt(account.id).keys shouldBe setOf("cellar")
            threads.close()
        }
    }

    @Nested
    inner class `A product that's already on` {
        @Test
        fun `changes nothing`() {
            // given
            val account = builder.anAccount(products = setOf(Module.CELLAR))
            val before = commands.changes(account.id).size

            // when
            turnOn(account.id, Module.CELLAR)

            // then
            accounts.get(account.id).products shouldBe setOf(Module.CELLAR)
            commands.changes(account.id).size shouldBe before
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `an account that doesn't exist`() {
            // when
            val refused =
                shouldThrow<NotFound> { turnOn(AccountId(UUID.randomUUID()), Module.CELLAR) }

            // then
            refused.code.key shouldBe "account.account.not_found"
        }
    }

    private fun turnOn(
        account: AccountId,
        product: Module,
        id: CommandId = CommandId.new(clock),
    ) = send(TurnProductOn.Command(account, product), by = AdminActor, commandId = id)

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
