package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import java.sql.Connection
import java.time.Instant
import java.util.UUID

interface CommandLog {
    fun claim(
        account: AccountId,
        id: CommandId,
        hash: ByteArray,
    ): Claim

    fun log(
        connection: Connection,
        entry: LogEntry,
    )

    fun finish(
        id: CommandId,
        run: RunId,
        result: String,
    )

    fun release(
        id: CommandId,
        run: RunId,
    )

    fun clearResults()
}

sealed interface Claim {
    data class New(
        val run: RunId,
    ) : Claim

    data object Running : Claim

    data object Written : Claim

    data class Done(
        val result: String,
    ) : Claim

    data object Reused : Claim
}

data class LogEntry(
    val id: CommandId,
    val account: AccountId,
    val name: String,
    val actorKind: String,
    val person: PersonId?,
    val occurredAt: Instant,
    val receivedAt: Instant,
    val run: RunId?,
)

@JvmInline
value class RunId(
    val value: UUID,
) {
    override fun toString() = "run:$value"
}
