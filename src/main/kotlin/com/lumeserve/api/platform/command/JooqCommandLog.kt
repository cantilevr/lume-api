package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.jooq.impl.DefaultConnectionProvider
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.sql.Connection
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID

@Component
class JooqCommandLog(
    private val db: DSLContext,
) : CommandLog {
    @Transactional
    override fun claim(
        @InAccount account: AccountId,
        id: CommandId,
        hash: ByteArray,
    ): Claim =
        (1..ATTEMPTS)
            .asSequence()
            .mapNotNull { attempt(account, id, hash) }
            .firstOrNull() ?: Claim.Running

    override fun log(
        connection: Connection,
        entry: LogEntry,
    ) {
        val db = db.configuration().derive(DefaultConnectionProvider(connection)).dsl()
        db.execute(
            """
            insert into platform.command
                (id, account_id, name, actor_kind, person_id, occurred_at, received_at)
            values (?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz)
            """.trimIndent(),
            entry.id.value,
            entry.account.value,
            entry.name,
            entry.actorKind,
            entry.person?.value,
            entry.occurredAt.inPostgres(),
            entry.receivedAt.inPostgres(),
        )
        if (entry.run != null) {
            val marked =
                db.execute(
                    "update platform.command_claim set state = 'written' " +
                        "where id = ? and run = ? and state = 'running'",
                    entry.id.value,
                    entry.run.value,
                )
            check(marked == 1) { "${entry.id} writes, but its claim isn't this run's" }
        }
    }

    @Transactional
    @OutsideAccount
    override fun finish(
        id: CommandId,
        run: RunId,
        result: String,
    ) {
        db.execute(
            "update platform.command_claim set state = 'done', result = ?::jsonb " +
                "where id = ? and run = ?",
            result,
            id.value,
            run.value,
        )
    }

    @Transactional
    @OutsideAccount
    override fun release(
        id: CommandId,
        run: RunId,
    ) {
        db.execute(
            "delete from platform.command_claim where id = ? and run = ? and state = 'running'",
            id.value,
            run.value,
        )
    }

    @Transactional
    @OutsideAccount
    override fun clearResults() {
        db.execute(
            """
            delete from platform.command_claim
            where (state <> 'running' and claimed_at < now() - interval '24 hours')
                or (state = 'running' and claimed_at < now() - interval '1 hour')
            """.trimIndent(),
        )
    }

    private fun attempt(
        account: AccountId,
        id: CommandId,
        hash: ByteArray,
    ): Claim? {
        val run = RunId(UUID.randomUUID())
        if (insertUnlessLogged(account, id, hash, run)) return Claim.New(run)
        val claim = storedClaim(id)
        return when {
            claim != null -> answerFor(claim, account, id, hash)
            logged(id) -> Claim.Written
            else -> null
        }
    }

    private fun insertUnlessLogged(
        account: AccountId,
        id: CommandId,
        hash: ByteArray,
        run: RunId,
    ): Boolean =
        db.execute(
            """
            insert into platform.command_claim
                (id, account_id, request_hash, run, state, claimed_at)
            select ?, ?, ?, ?, 'running', now()
            where not exists (select from platform.command where id = ?)
            on conflict (id) do nothing
            """.trimIndent(),
            id.value,
            account.value,
            hash,
            run.value,
            id.value,
        ) == 1

    private fun logged(id: CommandId): Boolean =
        db.fetchExists(db.selectOne().from("platform.command").where("id = ?", id.value))

    private fun answerFor(
        claim: StoredClaim,
        account: AccountId,
        id: CommandId,
        hash: ByteArray,
    ): Claim =
        when {
            claim.account != account.value || !claim.hash.contentEquals(hash) -> Claim.Reused
            claim.state == "written" -> Claim.Written
            claim.state == "done" -> Claim.Done(checkNotNull(claim.result))
            claim.stale -> takeOver(id)?.let(Claim::New) ?: Claim.Running
            else -> Claim.Running
        }

    private fun storedClaim(id: CommandId): StoredClaim? =
        db
            .fetchOne(
                """
                select account_id, request_hash, state, result::text as result,
                    claimed_at < now() - interval '1 minute' as stale
                from platform.command_claim where id = ?
                """.trimIndent(),
                id.value,
            )?.let {
                StoredClaim(
                    it.get("account_id", UUID::class.java),
                    it.get("request_hash", ByteArray::class.java),
                    it.get("state", String::class.java),
                    it.get("result", String::class.java),
                    it.get("stale", Boolean::class.java),
                )
            }

    private fun takeOver(id: CommandId): RunId? {
        val run = RunId(UUID.randomUUID())
        val changed =
            db.execute(
                """
                update platform.command_claim set claimed_at = now(), run = ?
                where id = ? and state = 'running' and claimed_at < now() - interval '1 minute'
                """.trimIndent(),
                run.value,
                id.value,
            )
        return run.takeIf { changed == 1 }
    }

    private fun Instant.inPostgres() = truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC)

    private class StoredClaim(
        val account: UUID,
        val hash: ByteArray,
        val state: String,
        val result: String?,
        val stale: Boolean,
    )

    private companion object {
        const val ATTEMPTS = 3
    }
}
