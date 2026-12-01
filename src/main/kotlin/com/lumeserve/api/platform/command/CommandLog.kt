package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import java.sql.Connection
import java.time.Instant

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
        result: String,
    )

    fun release(id: CommandId)

    fun clearResults()
}

sealed interface Claim {
    data object New : Claim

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
    val claimed: Boolean,
)
