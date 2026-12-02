package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Component
class JooqCommandLog(
    private val db: DSLContext,
) : CommandLog {
    @Transactional
    override fun claim(
        @InAccount account: AccountId,
        entry: LogEntry,
        hash: ByteArray,
    ): Claim {
        val run = RunId.new()
        return if (insert(account, entry, hash, run) == 1) {
            Claim.New(run)
        } else {
            answerFor(rowOf(entry.id), entry, hash)
        }
    }

    private fun answerFor(
        row: Row?,
        entry: LogEntry,
        hash: ByteArray,
    ): Claim =
        when {
            row == null -> {
                Claim.Reused
            }

            row.hash == null || !row.hash.contentEquals(hash) -> {
                Claim.Reused
            }

            row.state == WRITTEN -> {
                Claim.Written
            }

            row.state == DONE -> {
                Claim.Done(
                    checkNotNull(row.answer) { "${entry.id} is done with no answer" },
                )
            }

            row.stale -> {
                takeOver(entry.id)?.let(Claim::New) ?: Claim.Running
            }

            else -> {
                Claim.Running
            }
        }

    override fun written(
        account: AccountId,
        command: RunningCommand,
    ) {
        db.execute("select set_config('app.command_id', ?, true)", command.id.value.toString())
        val run = command.run
        if (run == null) {
            check(insert(account, command.entry, hash = null, run = null) == 1) {
                "${command.id} wasn't claimed, but its id is already logged"
            }
            return
        }
        val marked =
            db.execute(
                "update platform.command set state = 'written' " +
                    "where id = ? and run = ? and state = 'running'",
                command.id.value,
                run.value,
            )
        check(marked == 1) {
            "${command.id} opened a writing transaction, but its row isn't running under $run: " +
                "it was taken over, or this is its second writing transaction"
        }
    }

    @Transactional
    override fun finish(
        @InAccount account: AccountId,
        id: CommandId,
        run: RunId,
        answer: String,
    ) {
        val stored =
            db.execute(
                "update platform.command set state = 'done', result = ?::jsonb " +
                    "where id = ? and run = ?",
                answer,
                id.value,
                run.value,
            )
        check(stored == 1 || !exists(id)) { "$id was taken over from $run" }
    }

    @Transactional
    override fun deleteOld(
        @InAccount account: AccountId,
        before: Instant,
    ): Int =
        db.execute(
            "delete from platform.command where received_at < ?::timestamptz",
            before.inPostgres(),
        )

    private fun insert(
        account: AccountId,
        entry: LogEntry,
        hash: ByteArray?,
        run: RunId?,
    ): Int =
        db.execute(
            """
            insert into platform.command
                (id, account_id, name, actor_kind, person_id, occurred_at, received_at,
                 caused_by, request_hash, run, state, claimed_at)
            values (?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz, ?, ?, ?, ?,
                    case when ?::uuid is null then null else now() end)
            on conflict do nothing
            """.trimIndent(),
            entry.id.value,
            account.value,
            entry.name,
            entry.actorKind,
            entry.person?.value,
            entry.occurredAt.inPostgres(),
            entry.receivedAt.inPostgres(),
            entry.causedBy?.value,
            hash,
            run?.value,
            if (run == null) WRITTEN else RUNNING,
            run?.value,
        )

    private fun rowOf(id: CommandId): Row? =
        db
            .fetchOne(
                """
                select request_hash, state, result::text as answer,
                    claimed_at < now() - interval '1 minute' as stale
                from platform.command where id = ?
                """.trimIndent(),
                id.value,
            )?.let {
                Row(
                    it.get("request_hash", ByteArray::class.java),
                    it.get("state", String::class.java),
                    it.get("answer", String::class.java),
                    it.get("stale", Boolean::class.java) == true,
                )
            }

    private fun takeOver(id: CommandId): RunId? {
        val run = RunId.new()
        val changed =
            db.execute(
                """
                update platform.command set run = ?, claimed_at = now()
                where id = ? and state = 'running' and claimed_at < now() - interval '1 minute'
                """.trimIndent(),
                run.value,
                id.value,
            )
        return run.takeIf { changed == 1 }
    }

    private fun exists(id: CommandId): Boolean =
        db.fetchExists(db.selectOne().from("platform.command").where("id = ?", id.value))

    private class Row(
        val hash: ByteArray?,
        val state: String,
        val answer: String?,
        val stale: Boolean,
    )

    private companion object {
        const val RUNNING = "running"
        const val WRITTEN = "written"
        const val DONE = "done"
    }
}

private fun Instant.inPostgres() = truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC)
