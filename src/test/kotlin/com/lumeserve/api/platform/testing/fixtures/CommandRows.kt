package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.CommandJson
import com.lumeserve.api.platform.command.CommandLog
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.LogEntry
import com.lumeserve.api.platform.persistence.jooq.tables.records.CommandRecord
import com.lumeserve.api.platform.persistence.jooq.tables.references.COMMAND
import com.lumeserve.api.platform.persistence.jooq.tables.references.COMMAND_CHANGE
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.jooq.JSONB
import org.jooq.Query
import org.jooq.UpdateSetFirstStep
import org.jooq.UpdateSetMoreStep
import org.jooq.types.DayToSecond
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.UUID

@TestComponent
@Suppress("UnusedParameter")
class CommandRows(
    private val db: DSLContext,
    private val log: CommandLog,
    private val json: CommandJson,
) {
    fun claimRunning(
        account: AccountId,
        entry: LogEntry,
        command: Any,
    ) = log.claim(account, entry, json.hash(entry.name, command))

    @Transactional(readOnly = true)
    fun logged(
        @InAccount account: AccountId,
        id: CommandId,
    ): Logged? =
        db
            .selectFrom(COMMAND)
            .where(COMMAND.ID.eq(id.value))
            .fetchOne()
            ?.let(::loggedOf)

    @Transactional(readOnly = true)
    fun ids(
        @InAccount account: AccountId,
    ): List<UUID> =
        db
            .select(COMMAND.ID)
            .from(COMMAND)
            .orderBy(COMMAND.ID)
            .fetch { (id) -> id }

    @Transactional(readOnly = true)
    fun changes(
        @InAccount account: AccountId,
    ): List<Change> =
        db
            .selectFrom(COMMAND_CHANGE)
            .orderBy(COMMAND_CHANGE.ID)
            .fetch {
                Change(
                    CommandId(it.commandId),
                    it.tableName,
                    it.rowId,
                    it.before?.data(),
                    it.after?.data(),
                )
            }

    @Transactional
    fun rewriteChanges(
        @InAccount account: AccountId,
        statement: DSLContext.() -> Query,
    ) {
        db.statement().execute()
    }

    @Transactional
    fun backdateClaim(
        @InAccount account: AccountId,
        id: CommandId,
        by: Duration,
    ) = update(id) { set(COMMAND.CLAIMED_AT, COMMAND.CLAIMED_AT.minus(by.interval())) }

    @Transactional
    fun backdateReceipt(
        @InAccount account: AccountId,
        id: CommandId,
        by: Duration,
    ) = update(id) { set(COMMAND.RECEIVED_AT, COMMAND.RECEIVED_AT.minus(by.interval())) }

    @Transactional
    fun setState(
        @InAccount account: AccountId,
        id: CommandId,
        state: String,
    ) = update(id) { set(COMMAND.STATE, state) }

    @Transactional
    fun setAnswer(
        @InAccount account: AccountId,
        id: CommandId,
        answer: String,
    ) = update(id) { set(COMMAND.RESULT, JSONB.jsonb(answer)) }

    private fun update(
        id: CommandId,
        set: UpdateSetFirstStep<CommandRecord>.() -> UpdateSetMoreStep<CommandRecord>,
    ) {
        db
            .update(COMMAND)
            .set()
            .where(COMMAND.ID.eq(id.value))
            .execute()
    }

    private fun Duration.interval() = DayToSecond.valueOf(this)

    private fun loggedOf(row: CommandRecord) =
        Logged(
            row.name,
            row.actorKind,
            row.personId,
            row.occurredAt,
            row.receivedAt,
            row.state,
            row.requestHash != null,
            row.causedBy,
            row.connectionId,
        )

    data class Logged(
        val name: String,
        val actorKind: String,
        val person: UUID?,
        val occurredAt: Instant,
        val receivedAt: Instant,
        val state: String,
        val claimed: Boolean,
        val causedBy: UUID?,
        val connection: UUID?,
    )

    data class Change(
        val command: CommandId,
        val table: String,
        val row: UUID,
        val before: String?,
        val after: String?,
    )
}
