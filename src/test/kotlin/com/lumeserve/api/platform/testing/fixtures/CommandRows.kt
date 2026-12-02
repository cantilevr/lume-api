package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.CommandJson
import com.lumeserve.api.platform.command.CommandLog
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.LogEntry
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.jooq.Record
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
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
            .fetchOne(
                "select name, actor_kind, person_id, occurred_at, received_at, state, " +
                    "request_hash is not null as claimed, caused_by from platform.command where id = ?",
                id.value,
            )?.let(::loggedOf)

    @Transactional(readOnly = true)
    fun ids(
        @InAccount account: AccountId,
    ): List<UUID> =
        db.fetch("select id from platform.command order by id").map {
            it.get(0, UUID::class.java)
        }

    @Transactional(readOnly = true)
    fun changes(
        @InAccount account: AccountId,
    ): List<Change> =
        db
            .fetch(
                "select command_id, table_name, row_id, before::text, after::text " +
                    "from platform.command_change order by id",
            ).map {
                Change(
                    CommandId(it.get(0, UUID::class.java)),
                    it.get(1, String::class.java),
                    it.get(2, UUID::class.java),
                    it.get(3, String::class.java),
                    it.get(4, String::class.java),
                )
            }

    @Transactional
    fun rewriteChanges(
        @InAccount account: AccountId,
        statement: String,
    ) {
        db.execute(statement)
    }

    @Transactional
    fun backdateClaim(
        @InAccount account: AccountId,
        id: CommandId,
        by: Duration,
    ) = update(id, "claimed_at = claimed_at - ?::interval", "${by.toSeconds()} seconds")

    @Transactional
    fun backdateReceipt(
        @InAccount account: AccountId,
        id: CommandId,
        by: Duration,
    ) = update(id, "received_at = received_at - ?::interval", "${by.toSeconds()} seconds")

    @Transactional
    fun setState(
        @InAccount account: AccountId,
        id: CommandId,
        state: String,
    ) = update(id, "state = ?", state)

    @Transactional
    fun setAnswer(
        @InAccount account: AccountId,
        id: CommandId,
        answer: String,
    ) = update(id, "result = ?::jsonb", answer)

    private fun update(
        id: CommandId,
        set: String,
        value: String,
    ) {
        db.execute("update platform.command set $set where id = ?", value, id.value)
    }

    private fun loggedOf(row: Record) =
        Logged(
            row.get("name", String::class.java),
            row.get("actor_kind", String::class.java),
            row.get("person_id", UUID::class.java),
            row.get("occurred_at", OffsetDateTime::class.java).toInstant(),
            row.get("received_at", OffsetDateTime::class.java).toInstant(),
            row.get("state", String::class.java),
            row.get("claimed", Boolean::class.java),
            row.get("caused_by", UUID::class.java),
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
    )

    data class Change(
        val command: CommandId,
        val table: String,
        val row: UUID,
        val before: String?,
        val after: String?,
    )
}
