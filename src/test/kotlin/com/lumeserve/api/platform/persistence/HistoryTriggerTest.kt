package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.LogEntry
import com.lumeserve.api.platform.command.RunningCommand
import com.lumeserve.api.platform.persistence.jooq.tables.references.COMMAND_CHANGE
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.TestPostgres
import com.lumeserve.api.platform.testing.fixtures.module.Widgets
import com.lumeserve.api.platform.testing.fixtures.module.jooq.tables.references.WIDGET
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import tools.jackson.databind.json.JsonMapper
import java.sql.DriverManager
import java.time.Clock
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, CommandRows::class)
class HistoryTriggerTest(
    private val widgets: Widgets,
    private val rows: CommandRows,
) {
    private val clock = Clock.systemUTC()
    private val json = JsonMapper()

    @Test
    fun `each insert, update and delete is recorded with the command that made it`() {
        // given
        val account = anAccount()
        val adding = CommandId.new(clock)
        val renaming = CommandId.new(clock)
        val removing = CommandId.new(clock)

        // when
        val id = inCommand(adding) { widgets.add(account, "first") }
        inCommand(renaming) { widgets.rename(account, id, "second") }
        inCommand(removing) { widgets.remove(account, id) }

        // then
        val changes = rows.changes(account)
        changes.map { it.command } shouldBe listOf(adding, renaming, removing)
        changes.map { it.table }.distinct() shouldBe listOf("test_module.widget")
        changes.map { it.row }.distinct() shouldBe listOf(id)
        changes.map { nameIn(it.before) to nameIn(it.after) } shouldBe
            listOf(null to "first", "first" to "second", "second" to null)
    }

    @Test
    fun `rows a cascade deletes are recorded with the command that deleted their parent`() {
        // given
        val account = anAccount()
        val id = inCommand(CommandId.new(clock)) { widgets.add(account, "parent") }
        val parts = inCommand(CommandId.new(clock)) { widgets.addParts(account, id, count = 2) }
        val removing = CommandId.new(clock)

        // when
        inCommand(removing) { widgets.remove(account, id) }

        // then
        val removed = rows.changes(account).filter { it.command == removing }
        removed.map { it.table to it.row }.toSet() shouldBe
            setOf("test_module.widget" to id) + parts.map { "test_module.widget_part" to it }
        removed.map { it.after }.distinct() shouldBe listOf(null)
    }

    @Test
    fun `the app can't change or delete what was recorded`() {
        // given
        val account = anAccount()
        inCommand(CommandId.new(clock)) { widgets.add(account, "kept") }

        // when
        val changing =
            shouldThrowAny {
                rows.rewriteChanges(account) {
                    update(COMMAND_CHANGE).setNull(COMMAND_CHANGE.AFTER)
                }
            }
        val deleting =
            shouldThrowAny { rows.rewriteChanges(account) { deleteFrom(COMMAND_CHANGE) } }

        // then
        changing.reason shouldContain "permission denied"
        deleting.reason shouldContain "permission denied"
        rows.changes(account).map { nameIn(it.after) } shouldBe listOf("kept")
    }

    @Test
    fun `a write outside a command fails`() {
        // given
        val account = anAccount()

        // when
        val refused = shouldThrowAny { widgets.addOutsideCommand(account, "outside") }

        // then
        refused.reason shouldContain "written outside a command"
        widgets.countIn(account) shouldBe 0
        rows.changes(account).shouldBeEmpty()
    }

    @Test
    fun `a write as the owner, as a migration makes, passes unrecorded`() {
        // given
        val account = anAccount()
        val id = UUID.randomUUID()

        // when
        DriverManager
            .getConnection(TestPostgres.container.jdbcUrl, TestPostgres.OWNER, TestPostgres.OWNER)
            .use { connection ->
                DSL
                    .using(connection, SQLDialect.POSTGRES)
                    .insertInto(WIDGET)
                    .set(WIDGET.ACCOUNT_ID, account.value)
                    .set(WIDGET.ID, id)
                    .set(WIDGET.NAME, "migrated")
                    .execute()
            }

        // then
        widgets.nameOf(account, id) shouldBe "migrated"
        rows.changes(account).shouldBeEmpty()
    }

    private fun <R> inCommand(
        id: CommandId,
        write: () -> R,
    ): R {
        val now = clock.instant()
        val entry = LogEntry(id, "account:widgets:add", "system", null, now, now)
        return RunningCommand(entry, run = null).around(write)
    }

    private fun nameIn(row: String?) = row?.let { json.readTree(it).get("name").asString() }

    private fun anAccount() = AccountId(UUID.randomUUID())

    private val Throwable.reason: String
        get() = generateSequence(this) { it.cause }.last().message.orEmpty()
}
