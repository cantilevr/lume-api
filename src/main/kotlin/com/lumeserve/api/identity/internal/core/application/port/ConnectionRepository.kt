package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.shared.AccountId
import java.time.Instant

interface ConnectionRepository {
    fun find(
        account: AccountId,
        id: ConnectionId,
    ): Connection?

    fun lock(
        account: AccountId,
        id: ConnectionId,
    ): Connection?

    fun findAcrossAccounts(id: ConnectionId): Connection?

    fun listActive(
        account: AccountId,
        now: Instant,
    ): List<ConnectionRow>

    fun insert(connection: Connection)

    fun update(connection: Connection): Boolean

    fun deleteInactive(
        account: AccountId,
        now: Instant,
    ): List<ConnectionId>

    companion object {
        const val TABLE = "identity.connection"
    }
}
