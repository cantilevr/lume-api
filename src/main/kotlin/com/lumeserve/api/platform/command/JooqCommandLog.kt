package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.sql.Connection
import java.time.ZoneOffset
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
        if (insertUnlessLogged(account, id, hash)) {
            Claim.New
        } else {
            answerFor(account, id, hash)
        }

    override fun log(
        connection: Connection,
        entry: LogEntry,
    ) {
        val db = DSL.using(connection, SQLDialect.POSTGRES)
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
            entry.occurredAt.atOffset(ZoneOffset.UTC),
            entry.receivedAt.atOffset(ZoneOffset.UTC),
        )
        if (entry.claimed) {
            val marked =
                db.execute(
                    "update platform.command_claim set state = 'written' " +
                        "where id = ? and state = 'running'",
                    entry.id.value,
                )
            check(marked == 1) { "${entry.id} writes, but its claim isn't running" }
        }
    }

    @Transactional
    @OutsideAccount
    override fun finish(
        id: CommandId,
        result: String,
    ) {
        db.execute(
            "update platform.command_claim set state = 'done', result = ?::jsonb where id = ?",
            result,
            id.value,
        )
    }

    @Transactional
    @OutsideAccount
    override fun release(id: CommandId) {
        db.execute(
            "delete from platform.command_claim where id = ? and state = 'running'",
            id.value,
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

    private fun insertUnlessLogged(
        account: AccountId,
        id: CommandId,
        hash: ByteArray,
    ): Boolean =
        db.execute(
            """
            insert into platform.command_claim (id, account_id, request_hash, state, claimed_at)
            select ?, ?, ?, 'running', now()
            where not exists (select from platform.command where id = ?)
            on conflict (id) do nothing
            """.trimIndent(),
            id.value,
            account.value,
            hash,
            id.value,
        ) == 1

    private fun answerFor(
        account: AccountId,
        id: CommandId,
        hash: ByteArray,
    ): Claim {
        val claim = storedClaim(id) ?: return Claim.Written
        return when {
            claim.account != account.value || !claim.hash.contentEquals(hash) -> Claim.Reused
            claim.state == "written" -> Claim.Written
            claim.state == "done" -> Claim.Done(checkNotNull(claim.result))
            claim.stale && takeOver(id) -> Claim.New
            else -> Claim.Running
        }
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

    private fun takeOver(id: CommandId): Boolean =
        db.execute(
            """
            update platform.command_claim set claimed_at = now()
            where id = ? and state = 'running' and claimed_at < now() - interval '1 minute'
            """.trimIndent(),
            id.value,
        ) == 1

    private class StoredClaim(
        val account: UUID,
        val hash: ByteArray,
        val state: String,
        val result: String?,
        val stale: Boolean,
    )
}
