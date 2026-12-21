package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.LogEntry
import com.lumeserve.api.platform.command.RunningCommand
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.module.ErasingWidgets
import com.lumeserve.api.platform.testing.fixtures.module.Widgets
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.transaction.IllegalTransactionStateException
import java.time.Clock
import java.util.UUID

@SpringBootTest
@Import(TestDatabase::class, CommandRows::class, ErasingWidgets::class)
class ChangeHistoryTest(
    private val widgets: Widgets,
    private val erasing: ErasingWidgets,
    private val history: ChangeHistory,
    private val rows: CommandRows,
) {
    private val clock = Clock.systemUTC()

    @Test
    fun `erase deletes a gone row's change rows, its deletion's included, and counts them`() {
        // given
        val account = anAccount()
        val removed = inCommand { widgets.add(account, "removed") }
        inCommand { widgets.rename(account, removed, "renamed") }
        val kept = inCommand { widgets.add(account, "kept") }

        // when
        val erased = inCommand { erasing.removeAndErase(account, removed) }

        // then
        erased shouldBe 3
        rows.changes(account).map { it.row } shouldBe listOf(kept)
    }

    @Test
    fun `erase leaves another account's change rows`() {
        // given
        val account = anAccount()
        val other = anAccount()
        val theirs = inCommand { widgets.add(other, "theirs") }
        inCommand { widgets.remove(other, theirs) }

        // when
        val erased = inCommand { erasing.erase(account, listOf(theirs)) }

        // then
        erased shouldBe 0
        rows.changes(other).map { it.row } shouldBe listOf(theirs, theirs)
    }

    @Test
    fun `the function refuses outside an account`() {
        // given
        val account = anAccount()
        val id = aRemovedWidget(account)

        // when
        val refused = shouldThrowAny { erasing.eraseOutsideAccount(listOf(id)) }

        // then
        refused.reason shouldContain "outside any account"
        rows.changes(account).map { it.row } shouldBe listOf(id, id)
    }

    @Test
    fun `the function refuses outside a command`() {
        // given
        val account = anAccount()
        val id = aRemovedWidget(account)

        // when
        val refused = shouldThrowAny { erasing.eraseOutsideCommand(account, listOf(id)) }

        // then
        refused.reason shouldContain "outside a command"
        rows.changes(account).map { it.row } shouldBe listOf(id, id)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "platform.command",
            "platform.command_change",
            "platform.shedlock",
            "widget",
            "test_module.missing",
        ],
    )
    fun `the function refuses a table whose history isn't kept`(table: String) {
        // given
        val account = anAccount()
        val id = aRemovedWidget(account)

        // when
        val refused = shouldThrowAny { inCommand { erasing.erase(account, listOf(id), table) } }

        // then
        refused.reason shouldContain "can't be erased for $table"
        rows.changes(account).map { it.row } shouldBe listOf(id, id)
    }

    @Test
    fun `the function reads the real catalog, not a temporary table named after it`() {
        // given
        val account = anAccount()
        val id = aRemovedWidget(account)

        // when
        val refused =
            shouldThrowAny {
                inCommand {
                    erasing.eraseShadowingCatalog(account, listOf(id), "platform.event_publication")
                }
            }

        // then
        refused.reason shouldContain "isn't kept for"
    }

    @Test
    fun `the function refuses a relation it doesn't own, and runs none of its code`() {
        // given
        val account = anAccount()
        val id = aRemovedWidget(account)

        // when
        val refused =
            shouldThrowAny { inCommand { erasing.eraseThroughOwnView(account, listOf(id)) } }

        // then
        refused.reason shouldContain "isn't kept for"
        rows.changes(account).map { it.row } shouldBe listOf(id, id)
    }

    @Test
    fun `the function refuses when any id is still a row`() {
        // given
        val account = anAccount()
        val removed = aRemovedWidget(account)
        val live = inCommand { widgets.add(account, "live") }

        // when
        val refused = shouldThrowAny { inCommand { erasing.erase(account, listOf(removed, live)) } }

        // then
        refused.reason shouldContain "still exists"
        rows.changes(account).map { it.row } shouldBe listOf(removed, removed, live)
    }

    @Test
    fun `the function refuses an id that is still a row in another account`() {
        // given
        val account = anAccount()
        val theirs = inCommand { widgets.add(anAccount(), "theirs") }

        // when
        val refused = shouldThrowAny { inCommand { erasing.erase(account, listOf(theirs)) } }

        // then
        refused.reason shouldContain "still exists"
    }

    @Test
    fun `erase needs a transaction to join`() {
        // given
        val account = anAccount()
        val id = aRemovedWidget(account)

        // when
        shouldThrow<IllegalTransactionStateException> {
            history.erase(account, ErasingWidgets.TABLE, listOf(id))
        }

        // then
        rows.changes(account).map { it.row } shouldBe listOf(id, id)
    }

    private fun aRemovedWidget(account: AccountId): UUID {
        val id = inCommand { widgets.add(account, "removed") }
        inCommand { widgets.remove(account, id) }
        return id
    }

    private fun <R> inCommand(write: () -> R): R {
        val now = clock.instant()
        val entry =
            LogEntry(CommandId.new(clock), "account:widgets:erase", "system", null, now, now)
        return RunningCommand(entry, run = null).around(write)
    }

    private fun anAccount() = AccountId(UUID.randomUUID())

    private val Throwable.reason: String
        get() = generateSequence(this) { it.cause }.last().message.orEmpty()
}
