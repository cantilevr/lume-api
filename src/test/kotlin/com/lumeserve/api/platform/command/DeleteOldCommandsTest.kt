package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.jobs.AccountDirectory
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.module.CountedCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import java.time.Clock
import java.time.Duration
import java.util.UUID

@Import(TestGates::class, CommandRows::class, DeleteOldCommandsTest.ListedAccounts::class)
class DeleteOldCommandsTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val gates: TestGates,
    private val rows: CommandRows,
    private val accounts: ListedAccounts,
    private val job: DeleteOldCommands,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `the daily job deletes rows over 90 days old in every open account, and keeps the rest`() {
        // given
        val first = anAccount()
        val second = anAccount()
        val firstRecent = recentAfterAnOldIn(first)
        val secondRecent = recentAfterAnOldIn(second)
        accounts.listed = listOf(first, second)

        // when
        job.run()

        // then
        rows.ids(first) shouldBe listOf(firstRecent.value)
        rows.ids(second) shouldBe listOf(secondRecent.value)
        rows.changes(first).map { it.command }.distinct() shouldBe listOf(firstRecent)
        rows.changes(second).map { it.command }.distinct() shouldBe listOf(secondRecent)
    }

    private fun recentAfterAnOldIn(account: AccountId): CommandId {
        val person = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))
        gates.grant(person, account, TestPermissions.WIDGETS_COUNT)
        val old = CommandId.new(clock)
        val recent = CommandId.new(clock)
        send(CountedCommand(account, "widget-${UUID.randomUUID()}"), by = person, commandId = old)
        send(
            CountedCommand(account, "widget-${UUID.randomUUID()}"),
            by = person,
            commandId = recent,
        )
        rows.backdateReceipt(account, old, Duration.ofDays(90).plusMinutes(1))
        rows.backdateReceipt(account, recent, Duration.ofDays(90).minusMinutes(1))
        return recent
    }

    private fun anAccount() = AccountId(UUID.randomUUID())

    @TestComponent
    @Primary
    class ListedAccounts : AccountDirectory {
        @Volatile
        var listed: List<AccountId> = emptyList()

        override fun openAccounts(): List<AccountId> = listed
    }
}
