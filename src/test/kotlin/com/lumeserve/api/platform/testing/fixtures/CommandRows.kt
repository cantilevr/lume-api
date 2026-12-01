package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.CommandJson
import com.lumeserve.api.platform.command.CommandLog
import com.lumeserve.api.platform.command.InAccount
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
        id: CommandId,
        name: String,
        command: Any,
    ) {
        log.claim(account, id, json.hash(name, command))
    }

    @Transactional(readOnly = true)
    fun logged(
        @InAccount account: AccountId,
        id: CommandId,
    ): Logged? =
        db
            .fetchOne("$LOGGED where id = ?", id.value)
            ?.let(::loggedOf)

    @Transactional(readOnly = true)
    fun loggedIn(
        @InAccount account: AccountId,
    ): List<Logged> =
        db
            .fetch(LOGGED)
            .map(::loggedOf)

    fun stateOf(id: CommandId): String? =
        db
            .fetchOptional("select state from platform.command_claim where id = ?", id.value)
            .map { it.get(0, String::class.java) }
            .orElse(null)

    fun backdate(
        id: CommandId,
        by: Duration,
    ) {
        db.execute(
            "update platform.command_claim set claimed_at = claimed_at - ?::interval where id = ?",
            "${by.toSeconds()} seconds",
            id.value,
        )
    }

    fun setState(
        id: CommandId,
        state: String,
    ) {
        db.execute("update platform.command_claim set state = ? where id = ?", state, id.value)
    }

    fun forget(id: CommandId) {
        db.execute("delete from platform.command_claim where id = ?", id.value)
    }

    private fun loggedOf(row: Record) =
        Logged(
            row.get("name", String::class.java),
            row.get("actor_kind", String::class.java),
            row.get("person_id", UUID::class.java),
            row.get("occurred_at", OffsetDateTime::class.java).toInstant(),
        )

    data class Logged(
        val name: String,
        val actorKind: String,
        val person: UUID?,
        val occurredAt: Instant,
    )

    private companion object {
        const val LOGGED = "select name, actor_kind, person_id, occurred_at from platform.command"
    }
}
