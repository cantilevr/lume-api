package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.persistence.jooq.tables.references.COMMAND
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.JSONB
import org.jooq.impl.DSL
import org.jooq.impl.DSL.currentInstant
import org.jooq.types.DayToSecond
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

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
            check(command.firstWrite()) {
                "${command.id} opened a second writing transaction"
            }
            if (insert(account, command.entry, hash = null, run = null) == 0) {
                throw Conflict(PlatformErrors.COMMAND_ALREADY_DONE)
            }
            return
        }
        val marked =
            db
                .update(COMMAND)
                .set(COMMAND.STATE, WRITTEN)
                .where(COMMAND.ID.eq(command.id.value))
                .and(COMMAND.RUN.eq(run.value))
                .and(COMMAND.STATE.eq(RUNNING))
                .execute()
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
            db
                .update(COMMAND)
                .set(COMMAND.STATE, DONE)
                .set(COMMAND.RESULT, JSONB.jsonb(answer))
                .where(COMMAND.ID.eq(id.value))
                .and(COMMAND.RUN.eq(run.value))
                .execute()
        check(stored == 1 || !exists(id)) { "$id was taken over from $run" }
    }

    @Transactional
    override fun release(
        @InAccount account: AccountId,
        id: CommandId,
        run: RunId,
    ) {
        db
            .deleteFrom(COMMAND)
            .where(COMMAND.ID.eq(id.value))
            .and(COMMAND.RUN.eq(run.value))
            .and(COMMAND.STATE.eq(RUNNING))
            .execute()
    }

    @Transactional
    override fun deleteOld(
        @InAccount account: AccountId,
        before: Instant,
    ): Int =
        db
            .deleteFrom(COMMAND)
            .where(COMMAND.RECEIVED_AT.lt(before))
            .execute()

    private fun insert(
        account: AccountId,
        entry: LogEntry,
        hash: ByteArray?,
        run: RunId?,
    ): Int {
        val claimedAt = if (run == null) DSL.castNull(COMMAND.CLAIMED_AT) else currentInstant()
        return db
            .insertInto(COMMAND)
            .set(COMMAND.ID, entry.id.value)
            .set(COMMAND.ACCOUNT_ID, account.value)
            .set(COMMAND.NAME, entry.name)
            .set(COMMAND.ACTOR_KIND, entry.actorKind)
            .set(COMMAND.PERSON_ID, entry.person?.value)
            .set(COMMAND.CONNECTION_ID, entry.connection?.value)
            .set(COMMAND.OCCURRED_AT, entry.occurredAt)
            .set(COMMAND.RECEIVED_AT, entry.receivedAt)
            .set(COMMAND.CAUSED_BY, entry.causedBy?.value)
            .set(COMMAND.REQUEST_HASH, hash)
            .set(COMMAND.RUN, run?.value)
            .set(COMMAND.STATE, if (run == null) WRITTEN else RUNNING)
            .set(COMMAND.CLAIMED_AT, claimedAt)
            .onConflictDoNothing()
            .execute()
    }

    private fun rowOf(id: CommandId): Row? =
        db
            .select(
                COMMAND.REQUEST_HASH,
                COMMAND.STATE,
                COMMAND.RESULT,
                DSL.field(COMMAND.CLAIMED_AT.lt(aMinuteAgo())),
            ).from(COMMAND)
            .where(COMMAND.ID.eq(id.value))
            .fetchOne {
                Row(
                    it.value1(),
                    checkNotNull(it.value2()),
                    it.value3()?.data(),
                    it.value4() == true,
                )
            }

    private fun takeOver(id: CommandId): RunId? {
        val run = RunId.new()
        val changed =
            db
                .update(COMMAND)
                .set(COMMAND.RUN, run.value)
                .set(COMMAND.CLAIMED_AT, currentInstant())
                .where(COMMAND.ID.eq(id.value))
                .and(COMMAND.STATE.eq(RUNNING))
                .and(COMMAND.CLAIMED_AT.lt(aMinuteAgo()))
                .execute()
        return run.takeIf { changed == 1 }
    }

    private fun exists(id: CommandId): Boolean = db.fetchExists(COMMAND, COMMAND.ID.eq(id.value))

    private fun aMinuteAgo(): Field<Instant?> = currentInstant().minus(DayToSecond(0, 0, 1))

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
